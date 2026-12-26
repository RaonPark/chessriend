package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.user.domain.User

interface GetUserUseCase {
    /**
     * 로그인한 사용자를 읽는다.
     *
     * @throws org.raonpark.chessriend.shared.exception.UnauthorizedException 토큰은 유효하지만 사용자가 지워졌을 때
     */
    suspend fun getLoggedInUser(userId: Long): User
}
