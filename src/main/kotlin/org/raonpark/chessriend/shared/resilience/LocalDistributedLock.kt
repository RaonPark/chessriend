package org.raonpark.chessriend.shared.resilience

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration

/**
 * 로컬/단일 인스턴스용 인메모리 락.
 *
 * 만료 시각을 함께 보관하므로 코루틴이 비정상 종료되더라도 TTL 이후 자동으로 재획득 가능하다.
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_LOCAL,
    matchIfMissing = true,
)
class LocalDistributedLock(
    private val clock: Clock = Clock.systemUTC(),
) : DistributedLock {

    private data class LockEntry(
        val token: String,
        val expiresAtMillis: Long,
    )

    private val locks = ConcurrentHashMap<String, LockEntry>()

    override suspend fun tryLock(key: String, ttl: Duration): String? {
        val ttlMs = ttl.inWholeMilliseconds
        require(ttlMs > 0) { "ttl must be positive" }

        val now = clock.millis()
        val newToken = UUID.randomUUID().toString()
        var acquired = false

        locks.compute(key) { _, existing ->
            if (existing == null || existing.expiresAtMillis <= now) {
                acquired = true
                LockEntry(token = newToken, expiresAtMillis = now + ttlMs)
            } else {
                existing
            }
        }

        return if (acquired) newToken else null
    }

    override suspend fun unlock(key: String, token: String) {
        locks.computeIfPresent(key) { _, existing ->
            if (existing.token == token) null else existing
        }
    }
}
