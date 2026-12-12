package org.raonpark.chessriend.game.adapter.out.cache

import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey
import org.raonpark.chessriend.game.port.out.PositionEvalCache
import org.raonpark.chessriend.shared.resilience.InfraStoreProperties
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.time.Duration

private val log = KotlinLogging.logger {}

/**
 * 프로덕션/다중 인스턴스용 Reactive Redis 포지션 평가 캐시.
 *
 * 여러 서버 인스턴스가 Stockfish 평가 결과를 공유하며, Redis 일시 장애 시 fail-open 으로 동작한다.
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_REDIS,
)
class RedisPositionEvalCacheAdapter(
    private val redisTemplate: ReactiveStringRedisTemplate,
    private val objectMapper: ObjectMapper,
    private val infraProps: InfraStoreProperties,
    private val meterRegistry: MeterRegistry,
) : PositionEvalCache {

    override suspend fun get(key: PositionEvalKey): PositionEval? {
        val redisKey = toRedisKey(key)
        val raw = try {
            redisTemplate.opsForValue().get(redisKey).awaitSingleOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis position eval cache read failed: key=$redisKey" }
            null
        }

        if (raw == null) {
            record("miss")
            return null
        }

        return try {
            val parsed = objectMapper.readValue(raw, PositionEval::class.java)
            record("hit")
            parsed
        } catch (e: Exception) {
            log.warn(e) { "Redis position eval cache payload corrupt: key=$redisKey" }
            record("miss")
            null
        }
    }

    override suspend fun put(key: PositionEvalKey, eval: PositionEval) {
        val redisKey = toRedisKey(key)
        val ttl = Duration.ofHours(infraProps.redisCache.evalTtlHours)
        try {
            val payload = objectMapper.writeValueAsString(eval)
            redisTemplate.opsForValue().set(redisKey, payload, ttl).awaitSingleOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis position eval cache write failed: key=$redisKey" }
        }
    }

    private fun record(result: String) {
        meterRegistry.counter(LocalPositionEvalCacheAdapter.METRIC_NAME, "result", result, "layer", "redis").increment()
    }

    companion object {
        fun toRedisKey(key: PositionEvalKey): String =
            "chessriend:eval:${key.depth}:${key.multiPv}:${key.fenKey}"
    }
}
