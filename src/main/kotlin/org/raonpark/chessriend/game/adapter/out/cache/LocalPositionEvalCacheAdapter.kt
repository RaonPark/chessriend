package org.raonpark.chessriend.game.adapter.out.cache

import com.github.benmanes.caffeine.cache.Caffeine
import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.binder.cache.CaffeineCacheMetrics
import kotlinx.coroutines.CancellationException
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey
import org.raonpark.chessriend.game.port.out.PositionEvalCache
import org.raonpark.chessriend.game.port.out.PositionEvalRepository
import org.raonpark.chessriend.shared.resilience.InfraStoreProperties
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

private val log = KotlinLogging.logger {}

/**
 * 로컬/단일 인스턴스용 2단 포지션 평가 캐시.
 *
 * - L1: Caffeine 인메모리 LRU 캐시 (빠른 조회)
 * - L2: PostgreSQL `position_eval_cache` 테이블 (서버 재시작 후에도 평가 재사용)
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_LOCAL,
    matchIfMissing = true,
)
class LocalPositionEvalCacheAdapter(
    private val repository: PositionEvalRepository,
    infraProps: InfraStoreProperties,
    private val meterRegistry: MeterRegistry,
) : PositionEvalCache {

    private val l1 = Caffeine.newBuilder()
        .maximumSize(infraProps.localCache.maxSize)
        .expireAfterAccess(infraProps.localCache.expireAfterAccessMinutes, TimeUnit.MINUTES)
        .recordStats()
        .build<PositionEvalKey, PositionEval>()

    init {
        CaffeineCacheMetrics.monitor(meterRegistry, l1, "position_eval_l1")
    }

    override suspend fun get(key: PositionEvalKey): PositionEval? {
        l1.getIfPresent(key)?.let { hit ->
            record("hit", "l1")
            return hit
        }

        val fromDb = try {
            repository.findByKey(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "L2 position eval cache read failed: fenKey=${key.fenKey}" }
            null
        }

        if (fromDb != null) {
            l1.put(key, fromDb)
            record("hit", "l2")
            return fromDb
        }

        record("miss", "local")
        return null
    }

    override suspend fun put(key: PositionEvalKey, eval: PositionEval) {
        l1.put(key, eval)
        try {
            repository.upsert(key, eval)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "L2 position eval cache write failed: fenKey=${key.fenKey}" }
        }
    }

    private fun record(result: String, layer: String) {
        meterRegistry.counter(METRIC_NAME, "result", result, "layer", layer).increment()
    }

    companion object {
        const val METRIC_NAME = "chessriend.cache.eval"
    }
}
