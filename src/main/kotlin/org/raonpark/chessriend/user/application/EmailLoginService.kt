package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.InvalidCredentialsException
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.port.`in`.LoginWithEmailUseCase
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.stereotype.Service

private val log = KotlinLogging.logger {}

@Service
class EmailLoginService(
    private val userRepository: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val attemptLimiter: LoginAttemptLimiter,
    private val loginSessionOpener: LoginSessionOpener,
) : LoginWithEmailUseCase {

    override suspend fun login(email: EmailAddress, password: Password, network: ClientNetwork): LoginTokens {
        val credential = userRepository.findCredential(email.value)
        val attempt = attemptLimiter.acquire(email.value, network, credential?.passwordHash)
        // 가입되지 않은 이메일이어도 비교를 건너뛰지 않는다 (응답 시간이 달라진다)
        val matched = passwordHasher.matches(password, credential?.passwordHash)
        if (credential == null || !matched) throw InvalidCredentialsException()

        attemptLimiter.succeeded(attempt)
        log.info { "Login: userId=${credential.userId}, provider=EMAIL" }
        return loginSessionOpener.open(credential.userId)
    }
}
