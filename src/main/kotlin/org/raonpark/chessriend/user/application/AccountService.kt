package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.PasswordMismatchException
import org.raonpark.chessriend.shared.exception.UnauthorizedException
import org.raonpark.chessriend.user.domain.Account
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Nickname
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.`in`.GetUserUseCase
import org.raonpark.chessriend.user.port.`in`.ManageAccountUseCase
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.stereotype.Service

private val log = KotlinLogging.logger {}

@Service
class AccountService(
    private val getUser: GetUserUseCase,
    private val userRepository: UserRepository,
    private val passwordVerifier: PasswordVerifier,
    private val passwordHasher: PasswordHasher,
    private val accountWriter: EmailAccountWriter,
) : ManageAccountUseCase {

    override suspend fun getAccount(userId: Long): Account =
        userRepository.findAccount(userId) ?: throw UnauthorizedException("User no longer exists")

    override suspend fun changeNickname(userId: Long, nickname: Nickname): User {
        userRepository.setNickname(userId, nickname.value)
        return getUser.getLoggedInUser(userId)
    }

    override suspend fun changePassword(userId: Long, current: Password, new: Password, network: ClientNetwork): LoginTokens {
        val email = getUser.getLoggedInUser(userId).email
        val proof = passwordVerifier.verify(email, current, network) ?: throw PasswordMismatchException()
        val tokens = accountWriter.changePassword(proof, passwordHasher.hash(new)) ?: throw PasswordMismatchException()
        log.info { "Password changed: userId=$userId" }
        return tokens
    }
}
