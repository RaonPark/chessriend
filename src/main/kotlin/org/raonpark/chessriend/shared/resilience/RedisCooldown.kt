package org.raonpark.chessriend.shared.resilience

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.stereotype.Component
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.toJavaDuration

private val log = KotlinLogging.logger {}

/**
 * 프로덕션/다중 인스턴스용 Reactive Redis 쿨다운.
 *
 * - 시작: `SET key 1 PX ttl`
 * - 남은 시간: `PTTL` (키가 없거나 만료가 없으면 0)
 * - Redis 장애 때는 fail-open — 쿨다운이 없는 것으로 보고 막지 않는다
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_REDIS,
)
class RedisCooldown(
    private val redisTemplate: ReactiveStringRedisTemplate,
) : Cooldown {

    override suspend fun remaining(key: String): Duration {
        val redisKey = "$KEY_PREFIX$key"
        return try {
            val ttl = redisTemplate.getExpire(redisKey).awaitSingleOrNull()
            val ttlMs = ttl?.toMillis() ?: 0L
            if (ttlMs > 0) ttlMs.milliseconds else Duration.ZERO
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis cooldown read failed (fail-open): key=$key" }
            Duration.ZERO
        }
    }

    override suspend fun start(key: String, ttl: Duration) {
        require(ttl.isPositive()) { "ttl must be positive" }
        val redisKey = "$KEY_PREFIX$key"
        try {
            redisTemplate.opsForValue().set(redisKey, "1", ttl.toJavaDuration()).awaitSingleOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis cooldown write failed: key=$key" }
        }
    }

    companion object {
        private const val KEY_PREFIX = "chessriend:cooldown:"
    }
}
