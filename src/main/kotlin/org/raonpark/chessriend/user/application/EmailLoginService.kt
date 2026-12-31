package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.InvalidCredentialsException
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.port.`in`.LoginWithEmailUseCase
import org.springframework.stereotype.Service

private val log = KotlinLogging.logger {}

@Service
class EmailLoginService(
    private val passwordVerifier: PasswordVerifier,
    private val accountWriter: EmailAccountWriter,
) : LoginWithEmailUseCase {

    override suspend fun login(email: EmailAddress, password: Password, network: ClientNetwork): LoginTokens {
        val proof = passwordVerifier.verify(email.value, password, network) ?: throw InvalidCredentialsException()
        val tokens = accountWriter.login(proof) ?: throw InvalidCredentialsException()
        log.info { "Login: userId=${proof.userId}, provider=EMAIL" }
        return tokens
    }
}
