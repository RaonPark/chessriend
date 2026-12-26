package org.raonpark.chessriend.user.domain

import java.time.Duration

/** 비밀번호 재설정 링크에 담는 토큰 원문. 메일에만 있고 서버에는 [hash] 만 저장한다 */
data class PasswordResetToken(val value: String) {
    fun hash(): String = SecretTokens.sha256(value)

    override fun toString(): String = "PasswordResetToken(***)"

    companion object {
        val TTL: Duration = Duration.ofMinutes(30)

        fun generate(): PasswordResetToken = PasswordResetToken(SecretTokens.generate())
    }
}
