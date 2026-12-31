package org.raonpark.chessriend.user.domain

/**
 * 로그인 사용자.
 *
 * @property email 가입할 때의 이메일(소문자). 구글 쪽 주소가 바뀌어도 따라 바꾸지 않는다
 * @property nickname 가입할 때 자동으로 채운다. 구글은 이름, 이메일 가입은 [defaultNickname]
 * @property hasPassword 이메일로 가입했는지. 구글로 가입한 계정에는 비밀번호를 만들지 않는다
 */
data class User(
    val id: Long,
    val email: String,
    val nickname: String,
    val hasPassword: Boolean,
) {
    companion object {
        const val MAX_EMAIL_LENGTH = 254
        const val MAX_NICKNAME_LENGTH = 50

        /** 이름을 모를 때 쓸 닉네임 — 이메일 앞부분 */
        fun defaultNickname(email: String): String = email.substringBefore('@').take(MAX_NICKNAME_LENGTH)
    }
}
