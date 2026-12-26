package org.raonpark.chessriend.shared.resilience

import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.Expiry
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.toJavaDuration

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
        val window: Duration,
        var windowStartMillis: Long,
        var count: Int,
    )

    private val buckets = Caffeine.newBuilder()
        .maximumSize(MAX_BUCKETS)
        // 창보다 먼저 지우면 센 횟수가 사라진다
        .expireAfter(Expiry.accessing<String, WindowCounter> { _, counter -> counter.window.toJavaDuration() })
        .ticker { TimeUnit.MILLISECONDS.toNanos(clock.millis()) }
        .build<String, WindowCounter>()

    override suspend fun tryAcquire(key: String, maxPermits: Int, window: Duration): RateLimitDecision {
        require(maxPermits > 0) { "maxPermits must be positive" }
        val windowMs = window.inWholeMilliseconds
        require(windowMs > 0) { "window must be positive" }

        val now = clock.millis()
        val counter = buckets.get(key) { WindowCounter(window, windowStartMillis = now, count = 0) }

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

    override suspend fun reset(key: String) {
        buckets.invalidate(key)
    }

    companion object {
        private const val MAX_BUCKETS = 10_000L
    }
}
