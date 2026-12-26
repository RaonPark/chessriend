package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.SocialProfile
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.`in`.LoginWithSocialUseCase
import org.raonpark.chessriend.user.port.`in`.ManageLoginSessionUseCase
import org.raonpark.chessriend.user.port.out.AccessTokenIssuer
import org.raonpark.chessriend.user.port.out.LoginSessionRepository
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

private val log = KotlinLogging.logger {}

@Service
class LoginService(
    private val userRepository: UserRepository,
    private val loginSessionRepository: LoginSessionRepository,
    private val accessTokenIssuer: AccessTokenIssuer,
    private val clock: Clock,
) : LoginWithSocialUseCase, ManageLoginSessionUseCase {

    @Transactional
    override suspend fun login(profile: SocialProfile): LoginTokens {
        // 확인되지 않은 이메일로 계정을 만들면 남의 주소를 먼저 차지할 수 있다
        if (!profile.emailVerified) throw SocialLoginRejectedException("email is not verified")

        val user = findUser(profile) ?: register(profile)
        val now = clock.instant()
        loginSessionRepository.deleteExpired(user.id, now)
        val refreshToken = RefreshToken.generate()
        loginSessionRepository.insert(user.id, refreshToken.hash(), now + RefreshToken.TTL)
        log.info { "Login: userId=${user.id}, provider=${profile.provider}" }
        return LoginTokens(accessTokenIssuer.issue(user.id), refreshToken)
    }

    override suspend fun refresh(refreshToken: RefreshToken): LoginTokens? {
        val now = clock.instant()
        val userId = loginSessionRepository.extend(refreshToken.hash(), now, now + RefreshToken.TTL) ?: return null
        return LoginTokens(accessTokenIssuer.issue(userId), refreshToken)
    }

    override suspend fun logout(refreshToken: RefreshToken) {
        loginSessionRepository.deleteByTokenHash(refreshToken.hash())
    }

    private suspend fun findUser(profile: SocialProfile): User? =
        userRepository.findByIdentity(profile.provider, profile.providerUserId)

    private suspend fun register(profile: SocialProfile): User {
        val created = userRepository.insertIfEmailFree(profile.normalizedEmail, profile.initialNickname)
            // 이메일이 이미 있다 — 같은 계정의 첫 로그인이 동시에 두 번 들어왔으면 먼저 만든 쪽을 쓴다.
            // 다른 계정이면 자동으로 잇지 않는다(주소가 다른 사람에게 다시 배정됐을 수 있다)
            ?: return findUser(profile) ?: throw SocialLoginRejectedException("email is used by another account")
        userRepository.addIdentity(created.id, profile.provider, profile.providerUserId)
        log.info { "User registered: userId=${created.id}, provider=${profile.provider}" }
        return created
    }
}
