package org.raonpark.chessriend.user.application

import org.raonpark.chessriend.shared.exception.UnauthorizedException
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.`in`.GetUserUseCase
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.stereotype.Service

@Service
class UserService(
    private val userRepository: UserRepository,
) : GetUserUseCase {

    override suspend fun getLoggedInUser(userId: Long): User =
        userRepository.findById(userId) ?: throw UnauthorizedException("User no longer exists")
}
