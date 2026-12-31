package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.InvalidCredentialsException
import org.raonpark.chessriend.shared.exception.LoginBlockedException
import org.raonpark.chessriend.user.domain.AccessToken
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.LoginCredential
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordProof
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.UserRepository

class EmailLoginServiceTest : DescribeSpec({
    val users = mockk<UserRepository>()
    val hasher = mockk<PasswordHasher>()
    val limiter = mockk<LoginAttemptLimiter>()
    val accounts = mockk<EmailAccountWriter>()
    val service = EmailLoginService(PasswordVerifier(users, hasher, limiter), accounts)

    val email = EmailAddress.parse("alice@example.com")
    val password = Password("12345678")
    val network = ClientNetwork("203.0.113.1")

    beforeEach {
        clearMocks(users, hasher, limiter, accounts)
        coEvery { limiter.acquire(any(), any(), any()) } returns "key"
        coEvery { limiter.succeeded(any()) } just Runs
    }

    describe("login") {
        it("맞으면 틀린 횟수를 지우고 로그인시킨다") {
            val tokens = LoginTokens(AccessToken("a"), RefreshToken("r"))
            coEvery { users.findCredential("alice@example.com") } returns LoginCredential(7L, "hash")
            coEvery { hasher.matches(password, "hash") } returns true
            coEvery { accounts.login(PasswordProof(7L, "hash")) } returns tokens

            service.login(email, password, network) shouldBe tokens

            coVerify { limiter.acquire("alice@example.com", network, "hash") }
            coVerify { limiter.succeeded("key") }
        }

        // 세 경우 모두 비교를 한 번 하고 같은 예외를 던져야 가입 여부가 드러나지 않는다
        mapOf(
            "비밀번호가 틀림" to LoginCredential(7L, "hash"),
            "구글로만 로그인하는 계정" to LoginCredential(7L, null),
            "가입되지 않은 이메일" to null,
        ).forEach { (name, credential) ->
            it("$name — InvalidCredentialsException") {
                coEvery { users.findCredential(any()) } returns credential
                coEvery { hasher.matches(password, credential?.passwordHash) } returns false

                shouldThrow<InvalidCredentialsException> { service.login(email, password, network) }

                coVerify(exactly = 1) { hasher.matches(password, credential?.passwordHash) }
                coVerify(exactly = 0) {
                    limiter.succeeded(any())
                    accounts.login(any())
                }
            }
        }

        it("비교하는 동안 비밀번호가 바뀌었으면 틀린 것과 같다") {
            coEvery { users.findCredential(any()) } returns LoginCredential(7L, "hash")
            coEvery { hasher.matches(any(), any()) } returns true
            coEvery { accounts.login(any()) } returns null
            shouldThrow<InvalidCredentialsException> { service.login(email, password, network) }
        }

        it("막혔으면 비밀번호를 비교하지 않는다") {
            coEvery { users.findCredential(any()) } returns LoginCredential(7L, "hash")
            coEvery { limiter.acquire(any(), any(), any()) } throws LoginBlockedException(600)
            shouldThrow<LoginBlockedException> { service.login(email, password, network) }
            coVerify(exactly = 0) { hasher.matches(any(), any()) }
        }
    }
})
