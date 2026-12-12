package org.raonpark.chessriend.shared.resilience

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.data.redis.core.ReactiveValueOperations
import org.springframework.data.redis.core.script.RedisScript
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import kotlin.time.Duration.Companion.seconds

class RedisResilienceTest : DescribeSpec({

    describe("RedisRateLimiter") {
        it("Lua 스크립트가 허용(1, 0)을 반환하면 allowed=true") {
            val template = mockk<ReactiveStringRedisTemplate>()
            every { template.execute(any<RedisScript<List<*>>>(), listOf("chessriend:ratelimit:k1"), listOf("2", "1000")) } returns
                Flux.just(listOf(1L, 0L))

            val limiter = RedisRateLimiter(template)
            limiter.tryAcquire("k1", 2, 1.seconds) shouldBe RateLimitDecision(allowed = true, retryAfterMillis = 0L)
        }

        it("Lua 스크립트가 거부(0, 450)를 반환하면 allowed=false 와 retryAfterMillis=450") {
            val template = mockk<ReactiveStringRedisTemplate>()
            every { template.execute(any<RedisScript<List<*>>>(), listOf("chessriend:ratelimit:k1"), listOf("2", "1000")) } returns
                Flux.just(listOf(0L, 450L))

            val limiter = RedisRateLimiter(template)
            limiter.tryAcquire("k1", 2, 1.seconds) shouldBe RateLimitDecision(allowed = false, retryAfterMillis = 450L)
        }

        it("Redis 장애 시 fail-open 으로 허용한다") {
            val template = mockk<ReactiveStringRedisTemplate>()
            every { template.execute(any<RedisScript<List<*>>>(), any(), any()) } returns
                Flux.error(RuntimeException("redis connection refused"))

            val limiter = RedisRateLimiter(template)
            limiter.tryAcquire("k1", 2, 1.seconds).allowed shouldBe true
        }
    }

    describe("RedisDistributedLock") {
        it("SET NX PX 성공 시 토큰을 반환하고 unlock 시 Lua 스크립트로 토큰을 검증해 해제한다") {
            val template = mockk<ReactiveStringRedisTemplate>()
            val ops = mockk<ReactiveValueOperations<String, String>>()
            every { template.opsForValue() } returns ops
            every { ops.setIfAbsent("chessriend:lock:import:LICHESS:a", any(), any()) } returns Mono.just(true)
            every { template.execute(any<RedisScript<Long>>(), listOf("chessriend:lock:import:LICHESS:a"), any()) } returns
                Flux.just(1L)

            val lock = RedisDistributedLock(template)
            val token = lock.tryLock("import:LICHESS:a", 10.seconds)
            token.shouldNotBeNull()

            lock.unlock("import:LICHESS:a", token)
            verify(exactly = 1) {
                template.execute(any<RedisScript<Long>>(), listOf("chessriend:lock:import:LICHESS:a"), listOf(token))
            }
        }

        it("이미 잠겨 있으면(false) null 을 반환한다") {
            val template = mockk<ReactiveStringRedisTemplate>()
            val ops = mockk<ReactiveValueOperations<String, String>>()
            every { template.opsForValue() } returns ops
            every { ops.setIfAbsent("chessriend:lock:busy", any(), any()) } returns Mono.just(false)

            val lock = RedisDistributedLock(template)
            lock.tryLock("busy", 10.seconds).shouldBeNull()
        }
    }
})
