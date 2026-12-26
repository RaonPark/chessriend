package org.raonpark.chessriend.shared.resilience

import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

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
        .expireAfterAccess(MAX_WINDOW.inWholeMinutes, TimeUnit.MINUTES)
        .build<String, WindowCounter>()

    override suspend fun tryAcquire(key: String, maxPermits: Int, window: Duration): RateLimitDecision {
        require(maxPermits > 0) { "maxPermits must be positive" }
        val windowMs = window.inWholeMilliseconds
        require(windowMs > 0) { "window must be positive" }
        require(window <= MAX_WINDOW) { "window must be at most $MAX_WINDOW" }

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

    override suspend fun reset(key: String) {
        buckets.invalidate(key)
    }

    companion object {
        private const val MAX_BUCKETS = 10_000L

        /** 안 쓰는 기록을 지우는 시간. 이보다 긴 창을 쓰면 창이 끝나기 전에 센 횟수가 사라진다 */
        private val MAX_WINDOW = 2.hours
    }
}
