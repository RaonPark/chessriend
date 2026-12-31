package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.PasswordMismatchException
import org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
import org.raonpark.chessriend.user.domain.AccessToken
import org.raonpark.chessriend.user.domain.AuthProvider.GOOGLE
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordProof
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.SocialLinkResult
import org.raonpark.chessriend.user.domain.SocialProfile
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.`in`.GetUserUseCase
import org.raonpark.chessriend.user.port.out.LoginSessionRepository
import org.raonpark.chessriend.user.port.out.UserRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SocialLinkServiceTest : DescribeSpec({
    val now = Instant.parse("2026-12-31T00:00:00Z")
    val getUser = mockk<GetUserUseCase>()
    val verifier = mockk<PasswordVerifier>()
    val users = mockk<UserRepository>(relaxUnitFun = true)
    val sessions = mockk<LoginSessionRepository>(relaxUnitFun = true)
    val opener = mockk<LoginSessionOpener>()
    val service = SocialLinkService(getUser, verifier, SocialLinkWriter(users, sessions, opener, Clock.fixed(now, ZoneOffset.UTC)))

    val alice = User(7L, "alice@example.com", "Alice")
    val proof = PasswordProof(7L, "hash")
    val password = Password("password-1")
    val network = ClientNetwork("203.0.113.1")
    val loggedIn = RefreshToken("browser")
    val tokens = LoginTokens(AccessToken("a"), RefreshToken("r"))
    // 이메일이 다르고 구글이 주인임을 보장하지 않는 계정 — 로그인만으로는 이어지지 않는다
    val profile = SocialProfile(GOOGLE, "sub-1", "other@example.org", emailVerified = true, emailOwnerGuaranteed = false, name = "Alice")

    beforeEach {
        clearMocks(getUser, verifier, users, sessions, opener)
        coEvery { getUser.getLoggedInUser(7L) } returns alice
        coEvery { verifier.verify("alice@example.com", password, network) } returns proof
        coEvery { users.lockIfPasswordIs(7L, "hash") } returns true
        coEvery { sessions.findUserId(loggedIn.hash(), now) } returns 7L
        coEvery { opener.open(7L) } returns tokens
    }

    describe("link") {
        it("이메일이 다른 구글 계정도 잇는다") {
            coEvery { users.addIdentityIfFree(7L, profile) } returns true
            service.link(service.confirmPassword(7L, password, network), loggedIn, profile) shouldBe SocialLinkResult.LINKED
        }

        it("이미 이 사용자에 이어진 계정이면 이은 것으로 본다") {
            coEvery { users.addIdentityIfFree(any(), any()) } returns false
            coEvery { users.findByIdentity(GOOGLE, "sub-1") } returns alice
            service.link(proof, loggedIn, profile) shouldBe SocialLinkResult.LINKED
        }

        it("다른 사용자에 이어진 계정이면 알려 준다") {
            coEvery { users.addIdentityIfFree(any(), any()) } returns false
            coEvery { users.findByIdentity(GOOGLE, "sub-1") } returns alice.copy(id = 8L)
            service.link(proof, loggedIn, profile) shouldBe SocialLinkResult.USED_BY_OTHER_USER
        }

        it("이 사용자에 다른 구글 계정이 이미 이어져 있으면 거절한다") {
            coEvery { users.addIdentityIfFree(any(), any()) } returns false
            coEvery { users.findByIdentity(any(), any()) } returns null
            shouldThrow<SocialLoginRejectedException> { service.link(proof, loggedIn, profile) }
        }

        it("구글에 다녀오는 동안 비밀번호가 바뀌었거나 이메일이 확인되지 않았으면 잇지 않는다") {
            shouldThrow<SocialLoginRejectedException> { service.link(proof, loggedIn, profile.copy(emailVerified = false)) }
            coEvery { users.lockIfPasswordIs(any(), any()) } returns false
            shouldThrow<SocialLoginRejectedException> { service.link(proof, loggedIn, profile) }
            coVerify(exactly = 0) { users.addIdentityIfFree(any(), any()) }
        }
    }

    describe("link — 돌아온 브라우저의 로그인") {
        it("로그아웃했거나 다른 사람이 로그인했으면 잇지 않는다") {
            shouldThrow<SocialLoginRejectedException> { service.link(proof, null, profile) }
            listOf(null, 8L).forEach { userId ->
                coEvery { sessions.findUserId(any(), any()) } returns userId
                shouldThrow<SocialLoginRejectedException> { service.link(proof, loggedIn, profile) }
            }
            coVerify(exactly = 0) { users.addIdentityIfFree(any(), any()) }
        }
    }

    describe("unlink") {
        it("연결을 지운 뒤에 모든 로그인을 끊고, 지금 브라우저가 쓸 로그인을 새로 연다") {
            service.unlink(7L, GOOGLE, password, network) shouldBe tokens
            coVerifyOrder {
                users.removeIdentity(7L, GOOGLE)
                sessions.deleteByUser(7L)
                opener.open(7L)
            }
        }

        it("비밀번호가 맞지 않거나 없거나, 확인하는 동안 바뀌었으면 끊지 않는다") {
            coEvery { users.lockIfPasswordIs(any(), any()) } returns false
            shouldThrow<PasswordMismatchException> { service.unlink(7L, GOOGLE, password, network) }
            coEvery { verifier.verify(any(), any(), any()) } returns null
            shouldThrow<PasswordMismatchException> { service.unlink(7L, GOOGLE, password, network) }
            coVerify(exactly = 0) { users.removeIdentity(any(), any()) }
        }
    }
})
