package org.raonpark.chessriend.user.domain

/**
 * 로그인 수단까지 담은 내 계정.
 *
 * @property google 이어진 구글 계정. 없으면 null
 */
data class Account(
    val hasPassword: Boolean,
    val google: LinkedIdentity?,
)

/** @property email 그 외부 계정의 이메일. 주소를 저장하기 전에 이은 계정은 다시 로그인할 때까지 null */
data class LinkedIdentity(val email: String?)

/** 사람이 정한 닉네임. 앞뒤 공백을 뗀다. 프론트 `utils/credentials.ts` 와 짝 */
@JvmInline
value class Nickname private constructor(val value: String) {
    companion object {
        fun parse(raw: String): Nickname {
            val value = raw.trim()
            require(value.isNotEmpty() && value.length <= User.MAX_NICKNAME_LENGTH) {
                "Nickname must be 1..${User.MAX_NICKNAME_LENGTH} characters"
            }
            require(value.none { it.isISOControl() }) { "Nickname must not contain control characters" }
            return Nickname(value)
        }
    }
}

/**
 * [userId] 의 비밀번호가 맞았다는 증표. 저장할 때 [passwordHash] 가 그대로인지 다시 봐서,
 * 확인한 뒤에 비밀번호가 바뀌었으면 쓸 수 없게 한다. 로그에 남지 않게 [toString] 은 해시를 감춘다
 */
data class PasswordProof(
    val userId: Long,
    val passwordHash: String,
) {
    override fun toString(): String = "PasswordProof(userId=$userId)"
}

/** 로그인한 사용자에게 외부 계정을 이은 결과 */
enum class SocialLinkResult {
    LINKED,

    /** 그 외부 계정은 이미 다른 사용자에 이어져 있다 */
    USED_BY_OTHER_USER,
}
