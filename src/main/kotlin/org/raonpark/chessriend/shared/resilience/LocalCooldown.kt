package org.raonpark.chessriend.shared.resilience

import com.github.benmanes.caffeine.cache.Caffeine
import com.github.benmanes.caffeine.cache.Expiry
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * 로컬/단일 인스턴스용 인메모리 쿨다운.
 *
 * 값으로 끝나는 시각(ms)을 보관하고 [remaining] 은 그 시각과 [clock] 으로 계산한다.
 * Caffeine 만료는 지난 항목을 치우는 용도일 뿐이라, 만료 처리가 조금 늦어도 결과는 정확하다.
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_LOCAL,
    matchIfMissing = true,
)
class LocalCooldown(
    private val clock: Clock = Clock.systemUTC(),
) : Cooldown {

    // 항목마다 끝나는 시각이 달라 가변 만료(Expiry)를 쓴다
    private val endsAtByKey = Caffeine.newBuilder()
        .maximumSize(MAX_ENTRIES)
        .expireAfter(object : Expiry<String, Long> {
            override fun expireAfterCreate(key: String, endsAt: Long, currentTime: Long): Long =
                nanosUntil(endsAt)

            override fun expireAfterUpdate(key: String, endsAt: Long, currentTime: Long, currentDuration: Long): Long =
                nanosUntil(endsAt)

            override fun expireAfterRead(key: String, endsAt: Long, currentTime: Long, currentDuration: Long): Long =
                currentDuration
        })
        .build<String, Long>()

    override suspend fun remaining(key: String): Duration {
        val endsAt = endsAtByKey.getIfPresent(key) ?: return Duration.ZERO
        val leftMs = endsAt - clock.millis()
        return if (leftMs > 0) leftMs.milliseconds else Duration.ZERO
    }

    override suspend fun start(key: String, ttl: Duration) {
        require(ttl.isPositive()) { "ttl must be positive" }
        endsAtByKey.put(key, clock.millis() + ttl.inWholeMilliseconds)
    }

    private fun nanosUntil(endsAt: Long): Long =
        TimeUnit.MILLISECONDS.toNanos((endsAt - clock.millis()).coerceAtLeast(0))

    companion object {
        private const val MAX_ENTRIES = 10_000L
    }
}
