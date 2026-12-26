package org.raonpark.chessriend.user.domain

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * 추측할 수 없는 토큰을 만들고 해시한다. 원문은 브라우저나 메일에만 있고 서버에는 해시만 저장한다.
 * 무작위 256비트라 해시에 솔트가 필요 없다.
 */
internal object SecretTokens {
    private const val BYTES = 32
    val random = SecureRandom()

    fun generate(): String {
        val bytes = ByteArray(BYTES).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).toHexString()
}
