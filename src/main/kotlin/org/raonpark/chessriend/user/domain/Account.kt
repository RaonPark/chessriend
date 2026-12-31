package org.raonpark.chessriend.user.domain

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
