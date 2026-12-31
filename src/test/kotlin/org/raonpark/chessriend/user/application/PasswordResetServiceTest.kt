package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.mockk.Runs
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.MailDeliveryException
import org.raonpark.chessriend.shared.exception.MailRequestLimitException
import org.raonpark.chessriend.shared.exception.PasswordResetUnavailableException
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.LoginCredential
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordResetToken
import org.raonpark.chessriend.user.port.out.AuthMailSender
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.PasswordResetRepository
import org.raonpark.chessriend.user.port.out.UserRepository
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class PasswordResetServiceTest : DescribeSpec({
    val now = Instant.parse("2026-12-26T03:00:00Z")
    val users = mockk<UserRepository>()
    val resets = mockk<PasswordResetRepository>()
    val hasher = mockk<PasswordHasher>()
    val mail = mockk<AuthMailSender>()
    val limiter = mockk<AuthMailLimiter>()
    val accounts = mockk<EmailAccountWriter>()
    val service = PasswordResetService(
        users, resets, hasher, mail, limiter, accounts,
        AuthProperties(webBaseUrl = URI.create("https://chess.example")), Clock.fixed(now, ZoneOffset.UTC),
    )
    afterSpec { service.destroy() }

    val email = EmailAddress.parse("alice@example.com")
    val network = ClientNetwork("203.0.113.1")

    beforeEach {
        clearMocks(users, resets, hasher, mail, limiter, accounts)
        coEvery { users.findCredential(any()) } returns LoginCredential(7L, "hash")
        coEvery { resets.deleteExpired(any()) } just Runs
        coEvery { resets.insert(any(), any(), any()) } just Runs
        coEvery { mail.sendPasswordResetLink(any(), any()) } just Runs
        coEvery { limiter.acquire(any(), any()) } just Runs
        coEvery { limiter.sent(any()) } just Runs
        coEvery { accounts.resetPassword(any(), any()) } just Runs
    }

    describe("request") {
        it("30분짜리 링크를 보내고, 서버에는 링크에 담은 토큰의 해시만 남긴다") {
            val link = slot<URI>()
            coEvery { mail.sendPasswordResetLink("alice@example.com", capture(link)) } just Runs

            service.request(email, network)

            coVerify(timeout = 2_000) { mail.sendPasswordResetLink(any(), any()) }
            link.captured.toString() shouldStartWith "https://chess.example/reset-password#token="
            val token = PasswordResetToken(link.captured.fragment.removePrefix("token="))
            coVerify { resets.insert(7L, token.hash(), now + Duration.ofMinutes(30)) }
        }

        it("메일이 나가는 것을 기다리지 않고 끝난다") {
            val sending = CompletableDeferred<Unit>()
            coEvery { mail.sendPasswordResetLink(any(), any()) } coAnswers { sending.await() }
            service.request(email, network) // 기다린다면 여기서 멈춘다
            sending.complete(Unit)
        }

        listOf("가입되지 않은 이메일" to null, "구글로 가입한 계정" to LoginCredential(7L, null)).forEach { (name, credential) ->
            it("$name 이면 보내지 않지만, 조용히 끝나고 재전송 대기도 똑같이 건다") {
                coEvery { users.findCredential(any()) } returns credential
                service.request(email, network)
                coVerify(timeout = 2_000) { users.findCredential("alice@example.com") }
                coVerify { limiter.sent("alice@example.com") }
                delay(100) // 조회한 뒤에 보내는지 본다
                coVerify(exactly = 0) {
                    resets.insert(any(), any(), any())
                    mail.sendPasswordResetLink(any(), any())
                }
            }
        }

        it("발송에 실패해도 다음 요청은 정상으로 돈다") {
            coEvery { mail.sendPasswordResetLink(any(), any()) } throws MailDeliveryException("down") andThen Unit
            repeat(2) { service.request(email, network) }
            coVerify(timeout = 2_000, exactly = 2) { mail.sendPasswordResetLink(any(), any()) }
        }

        it("메일 제한에 걸리면 사용자를 찾지도 않는다") {
            coEvery { limiter.acquire(any(), any()) } throws MailRequestLimitException(60)
            shouldThrow<MailRequestLimitException> { service.request(email, network) }
            coVerify(exactly = 0) { users.findCredential(any()) }
        }
    }

    describe("confirm") {
        val token = PasswordResetToken("token")

        it("새 비밀번호의 해시로 바꾼다") {
            coEvery { resets.isUsable(token.hash(), now) } returns true
            coEvery { hasher.hash(Password("new-password")) } returns "new-hash"
            service.confirm(token, Password("new-password"))
            coVerify(exactly = 1) { accounts.resetPassword(token.hash(), "new-hash") }
        }

        it("쓸 수 없는 링크면 비밀번호를 계산하지 않는다") {
            coEvery { resets.isUsable(any(), any()) } returns false
            shouldThrow<PasswordResetUnavailableException> { service.confirm(token, Password("new-password")) }
            coVerify(exactly = 0) { hasher.hash(any()) }
        }
    }
})
