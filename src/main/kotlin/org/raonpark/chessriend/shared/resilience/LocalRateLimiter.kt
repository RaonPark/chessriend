package org.raonpark.chessriend.shared.resilience

import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/**
 * 로컬/단일 인스턴스용 Caffeine 기반 고정 윈도우 Rate Limiter.
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_LOCAL,
    matchIfMissing = true,
)
class LocalRateLimiter(
    private val clock: Clock = Clock.systemUTC(),
) : RateLimiter {

    private class WindowCounter(
        var windowStartMillis: Long,
        var count: Int,
    )

    private val buckets = Caffeine.newBuilder()
        .maximumSize(MAX_BUCKETS)
        .expireAfterAccess(BUCKET_EXPIRE_MINUTES, TimeUnit.MINUTES)
        .build<String, WindowCounter>()

    override suspend fun tryAcquire(key: String, maxPermits: Int, window: Duration): RateLimitDecision {
        require(maxPermits > 0) { "maxPermits must be positive" }
        val windowMs = window.inWholeMilliseconds
        require(windowMs > 0) { "window must be positive" }

        val now = clock.millis()
        val counter = buckets.get(key) { WindowCounter(windowStartMillis = now, count = 0) }

        return synchronized(counter) {
            if (now - counter.windowStartMillis >= windowMs) {
                counter.windowStartMillis = now
                counter.count = 0
            }
            if (counter.count < maxPermits) {
                counter.count++
                RateLimitDecision(allowed = true, retryAfterMillis = 0)
            } else {
                val retryAfter = (counter.windowStartMillis + windowMs - now).coerceAtLeast(1)
                RateLimitDecision(allowed = false, retryAfterMillis = retryAfter)
            }
        }
    }

    companion object {
        private const val MAX_BUCKETS = 10_000L
        private const val BUCKET_EXPIRE_MINUTES = 30L
    }
}
