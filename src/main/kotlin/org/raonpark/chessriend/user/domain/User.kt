package org.raonpark.chessriend.user.domain

/**
 * 로그인 사용자.
 *
 * @property email 가입할 때의 이메일(소문자). 구글 쪽 주소가 바뀌어도 따라 바꾸지 않는다
 * @property nickname 가입할 때 구글 이름으로 채운다
 */
data class User(
    val id: Long,
    val email: String,
    val nickname: String,
) {
    companion object {
        const val MAX_EMAIL_LENGTH = 254
        const val MAX_NICKNAME_LENGTH = 50
    }
}
