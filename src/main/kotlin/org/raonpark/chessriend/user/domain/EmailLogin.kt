package org.raonpark.chessriend.user.domain

/** 사람이 입력한 이메일. 앞뒤 공백을 떼고 소문자로 맞춘다 */
@JvmInline
value class EmailAddress private constructor(val value: String) {
    companion object {
        /**
         * 브라우저 `<input type="email">` 규칙 + 도메인에 점이 있어야 한다.
         * `@` 앞의 점은 처음·끝·연달아 올 수 없다(메일 라이브러리가 받지 않는다). 프론트 `utils/credentials.ts` 와 짝
         */
        private val PATTERN = Regex("[a-z0-9!#$%&'*+/=?^_`{|}~-]+(\\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*@[a-z0-9-]+(\\.[a-z0-9-]+)+")

        fun parse(raw: String): EmailAddress {
            val value = raw.trim().lowercase()
            require(value.length <= User.MAX_EMAIL_LENGTH && PATTERN.matches(value)) { "Invalid email address" }
            return EmailAddress(value)
        }
    }
}

/** 비밀번호 원문. 로그에 남지 않게 [toString] 은 값을 감춘다 */
data class Password(val value: String) {
    override fun toString(): String = "Password(***)"

    companion object {
        // 프론트 `utils/credentials.ts` 와 짝
        const val MIN_LENGTH = 8
        const val MAX_LENGTH = 128

        /** 새로 정하는 비밀번호. 로그인할 때 입력한 값은 규칙을 보지 않고 저장된 것과 비교만 한다 */
        fun choose(raw: String): Password {
            require(raw.length >= MIN_LENGTH) { "Password must be at least $MIN_LENGTH characters" }
            require(raw.length <= MAX_LENGTH) { "Password must be at most $MAX_LENGTH characters" }
            return Password(raw)
        }
    }
}

/** @property passwordHash null 이면 구글로만 로그인하는 계정 */
data class LoginCredential(
    val userId: Long,
    val passwordHash: String?,
)
