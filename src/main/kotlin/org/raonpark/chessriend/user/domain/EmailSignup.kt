package org.raonpark.chessriend.user.domain

import java.security.MessageDigest
import java.time.Duration
import java.time.Instant

/**
 * 가입 하나를 가리키는 토큰. 가입을 시작한 화면만 안다.
 * 코드를 이메일이 아니라 이 값으로 찾아야, 남이 내 이메일로 먼저 시작한 가입에 내가 받은 코드가 맞지 않는다.
 */
data class SignupId(val value: String) {
    fun hash(): String = SecretTokens.sha256(value)

    override fun toString(): String = "SignupId(***)"

    companion object {
        fun generate(): SignupId = SignupId(SecretTokens.generate())
    }
}

/** 메일로 보내는 6자리 코드 */
data class SignupCode(val value: String) {
    init {
        require(PATTERN.matches(value)) { "Signup code must be $LENGTH digits" }
    }

    /** 코드만 해시하면 경우의 수가 적어 금방 풀린다. DB에 없는 [signupId] 원문을 섞는다 */
    fun hash(signupId: SignupId): String = SecretTokens.sha256("${signupId.value}:$value")

    override fun toString(): String = "SignupCode(***)"

    companion object {
        const val LENGTH = 6
        const val MAX_FAILURES = 5
        val TTL: Duration = Duration.ofMinutes(10)

        private const val COMBINATIONS = 1_000_000
        private val PATTERN = Regex("[0-9]{$LENGTH}")

        fun generate(): SignupCode =
            SignupCode(SecretTokens.random.nextInt(COMBINATIONS).toString().padStart(LENGTH, '0'))
    }
}

/**
 * 코드 확인을 기다리는 가입.
 *
 * @property attempts 지금까지 코드를 확인한 횟수
 */
data class EmailSignup(
    val idHash: String,
    val email: String,
    val passwordHash: String,
    val codeHash: String,
    val codeExpiresAt: Instant,
    val attempts: Int = 0,
) {
    fun matches(code: SignupCode, signupId: SignupId): Boolean =
        MessageDigest.isEqual(codeHash.toByteArray(), code.hash(signupId).toByteArray())

    companion object {
        /** 코드를 확인하지 않은 가입을 두는 기간 */
        val RETENTION: Duration = Duration.ofDays(1)
    }
}
