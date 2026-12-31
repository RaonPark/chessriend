package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.EmailAlreadyRegisteredException
import org.raonpark.chessriend.shared.exception.MailDeliveryException
import org.raonpark.chessriend.shared.exception.MailRequestLimitException
import org.raonpark.chessriend.shared.exception.SignupCodeLimitException
import org.raonpark.chessriend.shared.exception.SignupCodeMismatchException
import org.raonpark.chessriend.shared.exception.SignupUnavailableException
import org.raonpark.chessriend.user.domain.AccessToken
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.EmailSignup
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.SignupCode
import org.raonpark.chessriend.user.domain.SignupId
import org.raonpark.chessriend.user.port.out.AuthMailSender
import org.raonpark.chessriend.user.port.out.EmailSignupRepository
import org.raonpark.chessriend.user.port.out.PasswordHasher
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class EmailSignupServiceTest : DescribeSpec({
    val now = Instant.parse("2026-12-26T03:00:00Z")
    val signups = mockk<EmailSignupRepository>()
    val hasher = mockk<PasswordHasher>()
    val mail = mockk<AuthMailSender>()
    val limiter = mockk<AuthMailLimiter>()
    val codeLimiter = mockk<SignupCodeLimiter>()
    val accounts = mockk<EmailAccountWriter>()
    val service = EmailSignupService(signups, hasher, mail, limiter, codeLimiter, accounts, Clock.fixed(now, ZoneOffset.UTC))

    val email = EmailAddress.parse("alice@example.com")
    val network = ClientNetwork("203.0.113.1")

    beforeEach {
        clearMocks(signups, hasher, mail, limiter, codeLimiter, accounts)
        coEvery { signups.insert(any()) } just Runs
        coEvery { signups.replaceCode(any(), any(), any()) } just Runs
        coEvery { signups.deleteCreatedBefore(any()) } just Runs
        coEvery { hasher.hash(any()) } returns "password-hash"
        coEvery { mail.sendSignupCode(any(), any()) } just Runs
        coEvery { limiter.acquire(any(), any()) } just Runs
        coEvery { limiter.sent(any()) } just Runs
        coEvery { codeLimiter.acquire(any(), any()) } just Runs
    }

    describe("start") {
        it("메일로 보낸 코드가 저장한 가입과 맞고, 코드는 10분 뒤 만료된다") {
            val saved = slot<EmailSignup>()
            val sent = slot<SignupCode>()
            coEvery { signups.insert(capture(saved)) } just Runs
            coEvery { mail.sendSignupCode("alice@example.com", capture(sent)) } just Runs

            val signupId = service.start(email, Password("12345678"), network)

            saved.captured.matches(sent.captured, signupId) shouldBe true
            saved.captured.idHash shouldBe signupId.hash()
            saved.captured.passwordHash shouldBe "password-hash"
            saved.captured.codeExpiresAt shouldBe now + Duration.ofMinutes(10)
            coVerify { signups.deleteCreatedBefore(now - Duration.ofDays(1)) }
            coVerifyOrder {
                limiter.acquire("alice@example.com", network)
                mail.sendSignupCode(any(), any())
                limiter.sent("alice@example.com")
            }
        }

        it("메일 제한에 걸리면 비밀번호를 계산하지도, 저장하지도, 보내지도 않는다") {
            coEvery { limiter.acquire(any(), any()) } throws MailRequestLimitException(60)
            shouldThrow<MailRequestLimitException> { service.start(email, Password("12345678"), network) }
            coVerify(exactly = 0) {
                hasher.hash(any())
                signups.insert(any())
                mail.sendSignupCode(any(), any())
            }
        }

        it("발송에 실패하면 알리고, 재전송 대기는 걸지 않는다") {
            coEvery { mail.sendSignupCode(any(), any()) } throws MailDeliveryException("down")
            shouldThrow<MailDeliveryException> { service.start(email, Password("12345678"), network) }
            coVerify(exactly = 0) { limiter.sent(any()) }
        }
    }

    describe("resendCode") {
        val id = SignupId("id")

        it("새 코드를 보내고 저장된 코드를 바꾼다") {
            val sent = slot<SignupCode>()
            coEvery { signups.findEmail(id.hash()) } returns "alice@example.com"
            coEvery { mail.sendSignupCode("alice@example.com", capture(sent)) } just Runs

            service.resendCode(id, network)

            coVerify { signups.replaceCode(id.hash(), sent.captured.hash(id), now + Duration.ofMinutes(10)) }
        }

        it("발송에 실패하면 이미 받은 코드를 그대로 둔다") {
            coEvery { signups.findEmail(any()) } returns "alice@example.com"
            coEvery { mail.sendSignupCode(any(), any()) } throws MailDeliveryException("down")
            shouldThrow<MailDeliveryException> { service.resendCode(id, network) }
            coVerify(exactly = 0) { signups.replaceCode(any(), any(), any()) }
        }

        it("보내는 동안 요청이 끊겨도(새로고침 등) 새 코드를 저장한다") {
            val sending = CompletableDeferred<Unit>()
            val delivered = CompletableDeferred<Unit>()
            coEvery { signups.findEmail(any()) } returns "alice@example.com"
            coEvery { mail.sendSignupCode(any(), any()) } coAnswers { sending.complete(Unit); delivered.await() }

            coroutineScope {
                val request = launch { service.resendCode(id, network) }
                sending.await()
                request.cancel()
                delivered.complete(Unit)
            }

            coVerify(exactly = 1) { signups.replaceCode(id.hash(), any(), any()) }
            coVerify(exactly = 1) { limiter.sent("alice@example.com") }
        }

        it("없는 가입이면 SignupUnavailableException") {
            coEvery { signups.findEmail(any()) } returns null
            shouldThrow<SignupUnavailableException> { service.resendCode(id, network) }
            coVerify(exactly = 0) { mail.sendSignupCode(any(), any()) }
        }
    }

    describe("verify") {
        val id = SignupId("id")
        fun signup(attempts: Int) =
            EmailSignup(id.hash(), "alice@example.com", "hash", SignupCode("418203").hash(id), now, attempts)

        it("맞으면 가입을 끝내고 로그인한다. 마지막 기회에 맞아도 된다") {
            val tokens = LoginTokens(AccessToken("a"), RefreshToken("r"))
            listOf(1, 5).forEach { attempts ->
                coEvery { signups.takeAttempt(id.hash(), now, 5) } returns signup(attempts)
                coEvery { accounts.completeSignup(signup(attempts)) } returns tokens
                service.verify(id, SignupCode("418203"), network) shouldBe tokens
            }
        }

        it("코드가 맞아도 이미 가입된 이메일이면 EmailAlreadyRegisteredException") {
            coEvery { signups.takeAttempt(any(), any(), any()) } returns signup(1)
            coEvery { accounts.completeSignup(any()) } returns null
            shouldThrow<EmailAlreadyRegisteredException> { service.verify(id, SignupCode("418203"), network) }
        }

        it("틀리면 다시 입력할 수 있고, 다섯 번째로 틀리면 그 코드는 끝난다") {
            coEvery { signups.takeAttempt(any(), any(), any()) } returnsMany listOf(signup(4), signup(5))
            shouldThrow<SignupCodeMismatchException> { service.verify(id, SignupCode("000000"), network) }
            shouldThrow<SignupUnavailableException> { service.verify(id, SignupCode("000000"), network) }
            coVerify(exactly = 0) { accounts.completeSignup(any()) }
        }

        it("새 코드를 받아 가며 너무 많이 틀렸으면 맞는 코드도 받지 않는다") {
            coEvery { signups.takeAttempt(any(), any(), any()) } returns signup(1)
            coEvery { codeLimiter.acquire("alice@example.com", network) } throws SignupCodeLimitException(60)
            shouldThrow<SignupCodeLimitException> { service.verify(id, SignupCode("418203"), network) }
            coVerify(exactly = 0) { accounts.completeSignup(any()) }
        }

        it("만료됐거나 없는 가입이면 SignupUnavailableException") {
            coEvery { signups.takeAttempt(any(), any(), any()) } returns null
            shouldThrow<SignupUnavailableException> { service.verify(id, SignupCode("418203"), network) }
        }
    }
})
