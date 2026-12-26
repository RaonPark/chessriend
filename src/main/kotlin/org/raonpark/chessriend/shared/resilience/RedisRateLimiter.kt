package org.raonpark.chessriend.shared.resilience

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactive.awaitFirstOrNull
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.stereotype.Component
import kotlin.time.Duration

private val log = KotlinLogging.logger {}

/**
 * 프로덕션/다중 인스턴스용 Reactive Redis Lua 스크립트 기반 Rate Limiter.
 *
 * `INCR` + `PEXPIRE` + `PTTL`을 단일 Lua 스크립트로 원자 실행하여
 * 여러 서버 인스턴스가 같은 외부 API 호출 한도를 정확히 공유한다.
 * Redis 일시 장애 시에는 fail-open(허용)으로 동작해 서비스 전체가 멈추지 않도록 한다.
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_REDIS,
)
class RedisRateLimiter(
    private val redisTemplate: ReactiveStringRedisTemplate,
) : RateLimiter {

    private val acquireScript = DefaultRedisScript(ACQUIRE_LUA, List::class.java)

    override suspend fun tryAcquire(key: String, maxPermits: Int, window: Duration): RateLimitDecision {
        require(maxPermits > 0) { "maxPermits must be positive" }
        val windowMs = window.inWholeMilliseconds
        require(windowMs > 0) { "window must be positive" }

        val redisKey = "$KEY_PREFIX$key"
        return try {
            val result = redisTemplate.execute(
                acquireScript,
                listOf(redisKey),
                listOf(maxPermits.toString(), windowMs.toString()),
            ).awaitFirstOrNull()

            val allowed = (result?.getOrNull(0) as? Number)?.toLong() == 1L
            val retryAfter = (result?.getOrNull(1) as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            RateLimitDecision(allowed = allowed, retryAfterMillis = if (allowed) 0L else retryAfter.coerceAtLeast(1L))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis rate limiter unavailable (fail-open): key=$key" }
            RateLimitDecision(allowed = true, retryAfterMillis = 0L)
        }
    }

    override suspend fun reset(key: String) {
        try {
            redisTemplate.delete("$KEY_PREFIX$key").awaitFirstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis rate limiter reset failed: key=$key" }
        }
    }

    companion object {
        private const val KEY_PREFIX = "chessriend:ratelimit:"

        // KEYS[1]: rate limit key
        // ARGV[1]: maxPermits, ARGV[2]: windowMs
        // 반환: { allowed(1|0), retryAfterMs }
        private val ACQUIRE_LUA = """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
                redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[2]))
            end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
                redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[2]))
                ttl = tonumber(ARGV[2])
            end
            if current <= tonumber(ARGV[1]) then
                return {1, 0}
            else
                return {0, ttl}
            end
        """.trimIndent()
    }
}
