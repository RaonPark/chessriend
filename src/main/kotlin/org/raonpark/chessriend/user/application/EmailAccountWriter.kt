package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.exception.PasswordResetUnavailableException
import org.raonpark.chessriend.shared.exception.SignupUnavailableException
import org.raonpark.chessriend.user.domain.EmailSignup
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.out.EmailSignupRepository
import org.raonpark.chessriend.user.port.out.LoginSessionRepository
import org.raonpark.chessriend.user.port.out.PasswordResetRepository
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

private val log = KotlinLogging.logger {}

/**
 * 이메일 주인임이 확인된 뒤의 저장을 한 트랜잭션으로 묶는다.
 *
 * 서비스와 나눈 이유: 코드를 틀린 횟수는 예외를 던져도 남아야 하고(롤백되면 무한히 시도할 수 있다),
 * 비밀번호 계산과 메일 발송이 도는 동안 DB 연결을 잡고 있지 않아야 한다.
 */
@Component
class EmailAccountWriter(
    private val userRepository: UserRepository,
    private val emailSignupRepository: EmailSignupRepository,
    private val passwordResetRepository: PasswordResetRepository,
    private val loginSessionRepository: LoginSessionRepository,
    private val loginSessionOpener: LoginSessionOpener,
    private val clock: Clock,
) {
    /** 사용자를 만들거나, 같은 이메일의 사용자에 비밀번호를 정하고 로그인시킨다 */
    @Transactional
    suspend fun completeSignup(signup: EmailSignup): LoginTokens {
        // 같은 코드를 동시에 두 번 보내면 한쪽만 지운다
        if (!emailSignupRepository.delete(signup.idHash)) throw SignupUnavailableException()

        val created = userRepository.insertIfEmailFree(signup.email, User.defaultNickname(signup.email))
        val userId = created?.id ?: takeOver(signup.email)
        userRepository.setPassword(userId, signup.passwordHash)
        log.info { "Email signup completed: userId=$userId, newUser=${created != null}" }
        return loginSessionOpener.open(userId)
    }

    /** 이미 있는 계정. 비밀번호가 바뀌는 경우에만 다른 기기를 로그아웃시킨다 */
    private suspend fun takeOver(email: String): Long {
        val existing = userRepository.findCredential(email) ?: throw SignupUnavailableException()
        if (existing.passwordHash != null) loginSessionRepository.deleteByUser(existing.userId)
        return existing.userId
    }

    @Transactional
    suspend fun resetPassword(tokenHash: String, passwordHash: String) {
        val userId = passwordResetRepository.consume(tokenHash, clock.instant())
            ?: throw PasswordResetUnavailableException()
        passwordResetRepository.deleteByUser(userId)
        userRepository.setPassword(userId, passwordHash)
        loginSessionRepository.deleteByUser(userId)
        log.info { "Password reset: userId=$userId" }
    }
}
