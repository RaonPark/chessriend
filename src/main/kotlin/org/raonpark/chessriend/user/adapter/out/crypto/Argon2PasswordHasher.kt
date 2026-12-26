package org.raonpark.chessriend.user.adapter.out.crypto

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.stereotype.Component

/**
 * Argon2id 는 일부러 느리고 메모리를 많이 쓰는 계산이다.
 * 요청이 몰려도 다른 일이 멈추거나 메모리가 모자라지 않게 동시에 [PARALLELISM] 개까지만 돌린다.
 */
@Component
class Argon2PasswordHasher : PasswordHasher {

    private val encoder = Argon2PasswordEncoder(SALT_BYTES, HASH_BYTES, LANES, MEMORY_KIB, ITERATIONS)
    private val dispatcher = Dispatchers.Default.limitedParallelism(PARALLELISM, "argon2")

    /** 비밀번호가 없는 계정·가입되지 않은 이메일과 비교할 때 쓴다 */
    private val decoyHash: String = requireNotNull(encoder.encode("decoy"))

    override suspend fun hash(password: Password): String =
        withContext(dispatcher) { requireNotNull(encoder.encode(password.value)) }

    override suspend fun matches(password: Password, hash: String?): Boolean =
        withContext(dispatcher) { encoder.matches(password.value, hash ?: decoyHash) } && hash != null

    companion object {
        private const val PARALLELISM = 2

        // OWASP 가 권하는 최소 설정. Spring 기본값은 메모리가 16MiB 라 이보다 약하다
        private const val MEMORY_KIB = 19 * 1024
        private const val ITERATIONS = 2
        private const val LANES = 1
        private const val SALT_BYTES = 16
        private const val HASH_BYTES = 32
    }
}
