package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.SocialProfile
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
    private val loginSessionOpener: LoginSessionOpener,
    private val clock: Clock,
) : LoginWithSocialUseCase, ManageLoginSessionUseCase {

    @Transactional
    override suspend fun login(profile: SocialProfile): LoginTokens {
        // 확인되지 않은 이메일을 받으면 남의 주소를 먼저 차지하거나 남의 계정에 이어질 수 있다
        if (!profile.emailVerified) throw SocialLoginRejectedException("email is not verified")

        val userId = findUserId(profile) ?: register(profile)
        log.info { "Login: userId=$userId, provider=${profile.provider}" }
        return loginSessionOpener.open(userId)
    }

    override suspend fun refresh(refreshToken: RefreshToken): LoginTokens? {
        val now = clock.instant()
        val userId = loginSessionRepository.extend(refreshToken.hash(), now, now + RefreshToken.TTL) ?: return null
        return LoginTokens(accessTokenIssuer.issue(userId), refreshToken)
    }

    override suspend fun logout(refreshToken: RefreshToken) {
        loginSessionRepository.deleteByTokenHash(refreshToken.hash())
    }

    private suspend fun findUserId(profile: SocialProfile): Long? =
        userRepository.findByIdentity(profile.provider, profile.providerUserId)?.id

    /** 처음 온 외부 계정. 같은 이메일의 사용자가 있으면 그 사용자에 잇고, 없으면 새로 만든다 */
    private suspend fun register(profile: SocialProfile): Long {
        val email = profile.normalizedEmail
        val userId = userRepository.insertIfEmailFree(email, profile.initialNickname)?.id
            ?: userRepository.findCredential(email)?.userId
            ?: throw SocialLoginRejectedException("user disappeared while logging in")
        if (userRepository.addIdentityIfFree(userId, profile.provider, profile.providerUserId)) {
            log.info { "Identity linked: userId=$userId, provider=${profile.provider}" }
            return userId
        }
        // 같은 계정의 첫 로그인이 동시에 두 번 들어왔으면 먼저 이은 쪽을 쓴다. 아니면 다른 구글 계정이 이미 이어져 있다
        return findUserId(profile) ?: throw SocialLoginRejectedException("email is used by another account")
    }
}
