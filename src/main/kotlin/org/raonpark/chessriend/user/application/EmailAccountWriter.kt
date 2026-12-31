package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.exception.PasswordResetUnavailableException
import org.raonpark.chessriend.shared.exception.SignupUnavailableException
import org.raonpark.chessriend.user.domain.EmailSignup
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.PasswordProof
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
        val userId = created?.id ?: takeOver(signup.email, signup.passwordHash)
        if (created != null) userRepository.setPassword(userId, signup.passwordHash)
        log.info { "Email signup completed: userId=$userId, newUser=${created != null}" }
        return loginSessionOpener.open(userId)
    }

    /** 이미 있는 계정. 비밀번호가 바뀌는 경우에만 다른 기기를 로그아웃시킨다 */
    private suspend fun takeOver(email: String, passwordHash: String): Long {
        val existing = userRepository.findCredential(email) ?: throw SignupUnavailableException()
        userRepository.setPassword(existing.userId, passwordHash)
        discardOldAccess(existing.userId, endSessions = existing.passwordHash != null)
        return existing.userId
    }

    /**
     * 비교하는 동안 비밀번호가 바뀌지 않았을 때만 로그인시킨다.
     * 확인하지 않으면 재설정이 모든 기기를 로그아웃시킨 직후에, 옛 비밀번호로 통과한 로그인이 새로 생긴다.
     *
     * @return [proof] 의 비밀번호가 더는 저장된 비밀번호가 아니면 null
     */
    @Transactional
    suspend fun login(proof: PasswordProof): LoginTokens? =
        if (userRepository.lockIfPasswordIs(proof.userId, proof.passwordHash)) loginSessionOpener.open(proof.userId) else null

    /**
     * 비밀번호를 바꾸고 모든 기기에서 로그아웃시킨 뒤, 지금 브라우저만 새로 로그인시킨다.
     *
     * @return [proof] 의 비밀번호가 더는 저장된 비밀번호가 아니면 바꾸지 않고 null
     */
    @Transactional
    suspend fun changePassword(proof: PasswordProof, passwordHash: String): LoginTokens? {
        if (!userRepository.replacePassword(proof.userId, proof.passwordHash, passwordHash)) return null
        discardOldAccess(proof.userId, endSessions = true)
        return loginSessionOpener.open(proof.userId)
    }

    @Transactional
    suspend fun resetPassword(tokenHash: String, passwordHash: String) {
        val userId = passwordResetRepository.consume(tokenHash, clock.instant())
            ?: throw PasswordResetUnavailableException()
        userRepository.setPassword(userId, passwordHash)
        discardOldAccess(userId, endSessions = true)
        log.info { "Password reset: userId=$userId" }
    }

    /** 전에 보낸 재설정 링크와 로그인을 못 쓰게 한다. 비밀번호를 바꾼 **뒤에** 불러야 [login] 과 겹쳐도 그 로그인 기록까지 지워진다 */
    private suspend fun discardOldAccess(userId: Long, endSessions: Boolean) {
        passwordResetRepository.deleteByUser(userId)
        if (endSessions) loginSessionRepository.deleteByUser(userId)
    }
}
