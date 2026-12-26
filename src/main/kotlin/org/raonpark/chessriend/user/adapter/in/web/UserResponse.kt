package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.user.domain.User

/** @property id Snowflake 라 JS 숫자로 표현할 수 없어 문자열로 준다 */
data class UserResponse(
    val id: String,
    val email: String,
    val nickname: String,
) {
    companion object {
        fun from(user: User): UserResponse = UserResponse(
            id = user.id.toString(),
            email = user.email,
            nickname = user.nickname,
        )
    }
}
