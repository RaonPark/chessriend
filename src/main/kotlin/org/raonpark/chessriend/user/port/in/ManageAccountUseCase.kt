package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.user.domain.Account
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Nickname
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.User

/** 로그인한 사용자가 자기 계정을 보고 고친다 */
interface ManageAccountUseCase {

    suspend fun getAccount(userId: Long): Account

    suspend fun changeNickname(userId: Long, nickname: Nickname): User

    /**
     * 비밀번호를 바꾸고 모든 기기에서 로그아웃시킨다.
     *
     * @return 지금 브라우저가 계속 쓸 새 로그인
     * @throws org.raonpark.chessriend.shared.exception.PasswordMismatchException [current] 가 맞지 않음
     * @throws org.raonpark.chessriend.shared.exception.LoginBlockedException 너무 많이 틀려서 잠시 막음
     */
    suspend fun changePassword(userId: Long, current: Password, new: Password, network: ClientNetwork): LoginTokens
}
