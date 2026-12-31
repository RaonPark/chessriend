package org.raonpark.chessriend.user.application

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordProof
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.stereotype.Component

/** 입력한 비밀번호가 맞는지 본다. 로그인과 계정 페이지가 틀린 횟수를 함께 센다 */
@Component
class PasswordVerifier(
    private val userRepository: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val attemptLimiter: LoginAttemptLimiter,
) {
    /**
     * @return 맞지 않거나, 비밀번호가 없는 계정이거나, 가입되지 않은 이메일이면 null
     * @throws org.raonpark.chessriend.shared.exception.LoginBlockedException 너무 많이 틀려서 잠시 막음
     */
    suspend fun verify(email: String, password: Password, network: ClientNetwork): PasswordProof? {
        val credential = userRepository.findCredential(email)
        val passwordHash = credential?.passwordHash
        val attempt = attemptLimiter.acquire(email, network, passwordHash)
        // 가입되지 않은 이메일이어도 비교를 건너뛰지 않는다 (응답 시간이 달라진다)
        val matched = passwordHasher.matches(password, passwordHash)
        if (passwordHash == null || !matched) return null

        attemptLimiter.succeeded(attempt)
        return PasswordProof(credential.userId, passwordHash)
    }
}
