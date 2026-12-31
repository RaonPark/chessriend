package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.user.domain.User

/**
 * @property id Snowflake 라 JS 숫자로 표현할 수 없어 문자열로 준다
 * @property hasPassword 이메일로 가입했는지. 프론트가 비밀번호 바꾸기를 보여 줄지 정한다
 */
data class UserResponse(
    val id: String,
    val email: String,
    val nickname: String,
    val hasPassword: Boolean,
) {
    companion object {
        fun from(user: User): UserResponse = UserResponse(
            id = user.id.toString(),
            email = user.email,
            nickname = user.nickname,
            hasPassword = user.hasPassword,
        )
    }
}
