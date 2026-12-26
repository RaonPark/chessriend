package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.RefreshToken

interface ManageLoginSessionUseCase {
    /** 로그인 유지 기간을 늘리고 새 액세스 토큰을 준다. 만료됐거나 없는 토큰이면 null */
    suspend fun refresh(refreshToken: RefreshToken): LoginTokens?

    /** 로그인 기록을 지운다. 이미 없으면 아무 일도 하지 않는다 */
    suspend fun logout(refreshToken: RefreshToken)
}
