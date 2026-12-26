package org.raonpark.chessriend.user.application

import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.port.out.AccessTokenIssuer
import org.raonpark.chessriend.user.port.out.LoginSessionRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

/** 누구인지 확인된 사용자를 로그인시킨다. 구글·이메일·가입 완료가 함께 쓴다 */
@Component
class LoginSessionOpener(
    private val loginSessionRepository: LoginSessionRepository,
    private val accessTokenIssuer: AccessTokenIssuer,
    private val clock: Clock,
) {
    @Transactional
    suspend fun open(userId: Long): LoginTokens {
        val now = clock.instant()
        loginSessionRepository.deleteExpired(userId, now)
        val refreshToken = RefreshToken.generate()
        loginSessionRepository.insert(userId, refreshToken.hash(), now + RefreshToken.TTL)
        return LoginTokens(accessTokenIssuer.issue(userId), refreshToken)
    }
}
