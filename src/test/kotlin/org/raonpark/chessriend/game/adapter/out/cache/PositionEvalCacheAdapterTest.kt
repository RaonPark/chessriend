package org.raonpark.chessriend.game.adapter.out.cache

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey
import org.raonpark.chessriend.game.port.out.PositionEvalRepository
import org.raonpark.chessriend.shared.resilience.InfraStoreProperties
import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.data.redis.core.ReactiveValueOperations
import reactor.core.publisher.Mono
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.time.Duration

class PositionEvalCacheAdapterTest : DescribeSpec({

    val key = PositionEvalKey.from("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", depth = 18, multiPv = 2)
    val eval = PositionEval(best = EvalScore(35, null), secondBest = EvalScore(15, null), bestMove = "e7e5")

    describe("LocalPositionEvalCacheAdapter (Caffeine L1 + PostgreSQL L2)") {
        it("L1 미스 → L2 적중 시 L1 을 채워 다음 조회는 L2 를 치지 않는다") {
            val repo = mockk<PositionEvalRepository>()
            val registry = SimpleMeterRegistry()
            val adapter = LocalPositionEvalCacheAdapter(repo, InfraStoreProperties(), registry)

            coEvery { repo.findByKey(key) } returns eval

            adapter.get(key) shouldBe eval
            adapter.get(key) shouldBe eval

            coVerify(exactly = 1) { repo.findByKey(key) }
            registry.counter(LocalPositionEvalCacheAdapter.METRIC_NAME, "result", "hit", "layer", "l2").count() shouldBe 1.0
            registry.counter(LocalPositionEvalCacheAdapter.METRIC_NAME, "result", "hit", "layer", "l1").count() shouldBe 1.0
        }

        it("L2 조회 오류가 나도 예외를 전파하지 않고 null(miss)로 fail-open 동작한다") {
            val repo = mockk<PositionEvalRepository>()
            val registry = SimpleMeterRegistry()
            val adapter = LocalPositionEvalCacheAdapter(repo, InfraStoreProperties(), registry)

            coEvery { repo.findByKey(key) } throws RuntimeException("db down")

            adapter.get(key).shouldBeNull()
            registry.counter(LocalPositionEvalCacheAdapter.METRIC_NAME, "result", "miss", "layer", "local").count() shouldBe 1.0
        }

        it("put 은 L1 과 L2 모두에 기록하고, L2 쓰기 오류가 나도 L1 에는 남는다") {
            val repo = mockk<PositionEvalRepository>()
            val registry = SimpleMeterRegistry()
            val adapter = LocalPositionEvalCacheAdapter(repo, InfraStoreProperties(), registry)

            coEvery { repo.upsert(key, eval) } throws RuntimeException("db write error")

            adapter.put(key, eval)
            adapter.get(key) shouldBe eval
        }
    }

    describe("RedisPositionEvalCacheAdapter") {
        val objectMapper = jacksonObjectMapper()

        it("Redis 에 저장된 JSON 평가를 역직렬화해 반환한다") {
            val template = mockk<ReactiveStringRedisTemplate>()
            val ops = mockk<ReactiveValueOperations<String, String>>()
            val registry = SimpleMeterRegistry()
            every { template.opsForValue() } returns ops
            val redisKey = RedisPositionEvalCacheAdapter.toRedisKey(key)
            every { ops.get(redisKey) } returns Mono.just(objectMapper.writeValueAsString(eval))

            val adapter = RedisPositionEvalCacheAdapter(template, objectMapper, InfraStoreProperties(), registry)

            adapter.get(key) shouldBe eval
            registry.counter(LocalPositionEvalCacheAdapter.METRIC_NAME, "result", "hit", "layer", "redis").count() shouldBe 1.0
        }

        it("Redis put 은 설정된 TTL 로 저장하고, Redis 장애 시 fail-open 으로 null 을 반환한다") {
            val template = mockk<ReactiveStringRedisTemplate>()
            val ops = mockk<ReactiveValueOperations<String, String>>()
            val registry = SimpleMeterRegistry()
            every { template.opsForValue() } returns ops
            val redisKey = RedisPositionEvalCacheAdapter.toRedisKey(key)
            every { ops.set(redisKey, any(), Duration.ofHours(24)) } returns Mono.just(true)
            every { ops.get(redisKey) } returns Mono.error(RuntimeException("redis down"))

            val props = InfraStoreProperties(redisCache = InfraStoreProperties.RedisCacheProperties(evalTtlHours = 24))
            val adapter = RedisPositionEvalCacheAdapter(template, objectMapper, props, registry)

            adapter.put(key, eval)
            adapter.get(key).shouldBeNull()
            registry.counter(LocalPositionEvalCacheAdapter.METRIC_NAME, "result", "miss", "layer", "redis").count() shouldBe 1.0
        }
    }
})
