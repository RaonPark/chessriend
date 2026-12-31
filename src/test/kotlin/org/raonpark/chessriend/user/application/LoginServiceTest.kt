package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowExactly
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import org.raonpark.chessriend.shared.exception.EmailLoginRequiredException
import org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
import org.raonpark.chessriend.user.domain.AccessToken
import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.LoginCredential
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.SocialProfile
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.out.AccessTokenIssuer
import org.raonpark.chessriend.user.port.out.LoginSessionRepository
import org.raonpark.chessriend.user.port.out.UserRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class LoginServiceTest : DescribeSpec({
    val now = Instant.parse("2026-12-26T03:00:00Z")
    val users = mockk<UserRepository>(relaxUnitFun = true)
    val sessions = mockk<LoginSessionRepository>(relaxUnitFun = true)
    val accessTokens = mockk<AccessTokenIssuer>()
    val clock = Clock.fixed(now, ZoneOffset.UTC)
    val service = LoginService(users, sessions, accessTokens, LoginSessionOpener(sessions, accessTokens, clock), clock)

    val alice = User(7L, "alice@example.com", "Alice", hasPassword = false)
    val profile = SocialProfile(AuthProvider.GOOGLE, "sub-1", "Alice@Example.com", emailVerified = true, emailOwnerGuaranteed = true, name = "Alice")

    beforeEach {
        clearMocks(users, sessions, accessTokens)
        every { accessTokens.issue(any()) } answers { AccessToken("access-${firstArg<Long>()}") }
    }

    describe("login") {
        it("이미 있는 구글 계정이면 사용자를 새로 만들지 않고 토큰을 준다") {
            coEvery { users.findByIdentity(AuthProvider.GOOGLE, "sub-1") } returns alice

            val tokens = service.login(profile)

            tokens.accessToken shouldBe AccessToken("access-7")
            coVerify(exactly = 0) { users.insertIfEmailFree(any(), any()) }
            coVerify { sessions.insert(7L, tokens.refreshToken.hash(), now + Duration.ofDays(30)) }
        }

        it("그 사용자의 만료된 로그인 기록을 먼저 지운다") {
            coEvery { users.findByIdentity(any(), any()) } returns alice

            service.login(profile)

            coVerifyOrder {
                sessions.deleteExpired(7L, now)
                sessions.insert(7L, any(), any())
            }
        }

        it("처음 온 계정이면 소문자 이메일로 사용자와 연결을 만든다") {
            coEvery { users.findByIdentity(any(), any()) } returns null
            coEvery { users.insertIfEmailFree("alice@example.com", "Alice") } returns alice
            coEvery { users.addIdentityIfFree(7L, AuthProvider.GOOGLE, "sub-1") } returns true

            service.login(profile).accessToken shouldBe AccessToken("access-7")

            coVerify(exactly = 1) { users.addIdentityIfFree(7L, AuthProvider.GOOGLE, "sub-1") }
        }

        it("이메일이 확인되지 않은 계정은 아무것도 읽거나 만들지 않고 거절한다") {
            shouldThrow<SocialLoginRejectedException> { service.login(profile.copy(emailVerified = false)) }

            coVerify(exactly = 0) {
                users.findByIdentity(any(), any())
                users.insertIfEmailFree(any(), any())
                sessions.insert(any(), any(), any())
            }
        }

        it("같은 이메일로 가입한 사용자가 있으면 새로 만들지 않고 그 사용자에 잇는다") {
            coEvery { users.findByIdentity(any(), any()) } returns null
            coEvery { users.insertIfEmailFree(any(), any()) } returns null
            coEvery { users.findCredential("alice@example.com") } returns LoginCredential(7L, "hash")
            coEvery { users.addIdentityIfFree(7L, AuthProvider.GOOGLE, "sub-1") } returns true

            service.login(profile).accessToken shouldBe AccessToken("access-7")

            // 비밀번호와 다른 기기의 로그인은 그대로 둔다
            coVerify(exactly = 0) {
                users.setPassword(any(), any())
                sessions.deleteByUser(any())
            }
        }

        it("지금도 그 이메일의 주인인지 보장되지 않으면, 새 사용자는 만들지만 있는 사용자에는 잇지 않는다") {
            val unsure = profile.copy(emailOwnerGuaranteed = false)
            coEvery { users.findByIdentity(any(), any()) } returns null
            coEvery { users.insertIfEmailFree(any(), any()) } returnsMany listOf(alice, null)
            coEvery { users.findCredential("alice@example.com") } returns LoginCredential(7L, "hash")
            coEvery { users.addIdentityIfFree(7L, any(), any()) } returns true

            service.login(unsure).accessToken shouldBe AccessToken("access-7")
            shouldThrow<EmailLoginRequiredException> { service.login(unsure) }

            coVerify(exactly = 1) { users.addIdentityIfFree(any(), any(), any()) }
            coVerify(exactly = 1) { sessions.insert(any(), any(), any()) }
        }

        it("그 이메일의 사용자에 다른 구글 계정이 이미 이어져 있으면 거절한다. 비밀번호가 있을 때만 이메일로 로그인하라고 한다") {
            coEvery { users.findByIdentity(any(), any()) } returns null
            coEvery { users.insertIfEmailFree(any(), any()) } returns null
            coEvery { users.addIdentityIfFree(any(), any(), any()) } returns false

            coEvery { users.findCredential(any()) } returns LoginCredential(7L, "hash")
            shouldThrow<EmailLoginRequiredException> { service.login(profile) }
            coEvery { users.findCredential(any()) } returns LoginCredential(7L, null)
            shouldThrowExactly<SocialLoginRejectedException> { service.login(profile) }

            coVerify(exactly = 0) { sessions.insert(any(), any(), any()) }
        }

        it("같은 계정의 첫 로그인이 동시에 두 번 들어오면 먼저 만든 사용자로 로그인한다") {
            coEvery { users.findByIdentity(any(), any()) } returnsMany listOf(null, alice)
            coEvery { users.insertIfEmailFree(any(), any()) } returns null
            coEvery { users.findCredential(any()) } returns LoginCredential(7L, null)
            coEvery { users.addIdentityIfFree(any(), any(), any()) } returns false

            service.login(profile).accessToken shouldBe AccessToken("access-7")

            coEvery { users.findByIdentity(any(), any()) } returnsMany listOf(null, alice)
            service.login(profile.copy(emailOwnerGuaranteed = false)).accessToken shouldBe AccessToken("access-7")
        }
    }

    describe("refresh") {
        val token = RefreshToken("refresh")

        it("살아 있는 기록이면 만료를 30일 뒤로 늘리고 같은 리프레시 토큰을 돌려준다") {
            coEvery { sessions.extend(token.hash(), now, now + Duration.ofDays(30)) } returns 7L

            val tokens = service.refresh(token)

            tokens?.accessToken shouldBe AccessToken("access-7")
            tokens?.refreshToken shouldBe token
        }

        it("만료됐거나 없는 기록이면 null") {
            coEvery { sessions.extend(any(), any(), any()) } returns null
            service.refresh(token).shouldBeNull()
        }
    }

    describe("logout") {
        it("원문이 아니라 해시로 기록을 지운다") {
            service.logout(RefreshToken("refresh"))
            coVerify(exactly = 1) { sessions.deleteByTokenHash(RefreshToken("refresh").hash()) }
        }
    }
})
