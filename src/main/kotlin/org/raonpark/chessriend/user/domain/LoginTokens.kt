package org.raonpark.chessriend.user.domain

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64

/** 요청마다 로그인 상태를 증명하는 짧은 토큰(JWT). 로그에 남지 않게 [toString] 은 값을 감춘다 */
data class AccessToken(val value: String) {
    override fun toString(): String = "AccessToken(***)"

    companion object {
        val TTL: Duration = Duration.ofMinutes(15)
    }
}

/**
 * 로그인 유지용 토큰 원문. 브라우저 쿠키에만 있고 서버에는 [hash] 만 저장한다.
 * 무작위 256비트라 해시에 솔트가 필요 없다.
 */
data class RefreshToken(val value: String) {

    fun hash(): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).toHexString()

    override fun toString(): String = "RefreshToken(***)"

    companion object {
        /** 마지막으로 쓴 때부터의 수명 — 재발급할 때마다 다시 늘어난다 */
        val TTL: Duration = Duration.ofDays(30)

        private const val BYTES = 32
        private val random = SecureRandom()

        fun generate(): RefreshToken {
            val bytes = ByteArray(BYTES).also(random::nextBytes)
            return RefreshToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
        }
    }
}

/** 로그인하거나 재발급했을 때 브라우저에 줄 토큰 한 벌 */
data class LoginTokens(
    val accessToken: AccessToken,
    val refreshToken: RefreshToken,
)
