package org.raonpark.chessriend.shared.resilience

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import org.raonpark.chessriend.support.MutableClock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ResilienceUnitTest : DescribeSpec({

    describe("LocalRateLimiter") {
        it("윈도우 내 허용 횟수를 초과하면 거부하고 윈도우 경과 후 다시 허용한다") {
            val clock = MutableClock()
            val limiter = LocalRateLimiter(clock)

            limiter.tryAcquire("k1", maxPermits = 2, window = 1.seconds).allowed shouldBe true
            limiter.tryAcquire("k1", maxPermits = 2, window = 1.seconds).allowed shouldBe true

            val denied = limiter.tryAcquire("k1", maxPermits = 2, window = 1.seconds)
            denied.allowed shouldBe false
            denied.retryAfterMillis shouldBeGreaterThan 0L

            clock.advanceMillis(1_000L)
            limiter.tryAcquire("k1", maxPermits = 2, window = 1.seconds).allowed shouldBe true
        }

        it("초기화하면 그 키만 처음부터 다시 센다") {
            val limiter = LocalRateLimiter(MutableClock())
            listOf("a", "b").forEach { limiter.tryAcquire(it, maxPermits = 1, window = 1.seconds) }

            limiter.reset("a")

            limiter.tryAcquire("a", maxPermits = 1, window = 1.seconds).allowed shouldBe true
            limiter.tryAcquire("b", maxPermits = 1, window = 1.seconds).allowed shouldBe false
        }

        it("윈도우가 길어도 끝나기 전에는 센 횟수를 잊지 않는다") {
            val clock = MutableClock()
            val limiter = LocalRateLimiter(clock)
            limiter.tryAcquire("k", maxPermits = 1, window = 24.hours).allowed shouldBe true
            clock.advanceMillis(23.hours.inWholeMilliseconds)
            limiter.tryAcquire("k", maxPermits = 1, window = 24.hours).allowed shouldBe false
        }
    }

    describe("LocalDistributedLock") {
        it("같은 키는 동시에 획득할 수 없고, 잘못된 토큰으로는 해제되지 않는다") {
            val clock = MutableClock()
            val lock = LocalDistributedLock(clock)

            val token = lock.tryLock("import:LICHESS:magnus", 10.seconds)
            token.shouldNotBeNull()
            lock.tryLock("import:LICHESS:magnus", 10.seconds).shouldBeNull()

            // 타 소유자 토큰으로 해제 시도 → 무시
            lock.unlock("import:LICHESS:magnus", "wrong-token")
            lock.tryLock("import:LICHESS:magnus", 10.seconds).shouldBeNull()

            // 정상 토큰으로 해제 후 재획득 가능
            lock.unlock("import:LICHESS:magnus", token)
            lock.tryLock("import:LICHESS:magnus", 10.seconds).shouldNotBeNull()
        }

        it("TTL 이 만료되면 자동 재획득 가능하다") {
            val clock = MutableClock()
            val lock = LocalDistributedLock(clock)

            lock.tryLock("k-ttl", 5.seconds).shouldNotBeNull()
            clock.advanceMillis(5_001L)
            lock.tryLock("k-ttl", 5.seconds).shouldNotBeNull()
        }
    }

    describe("LocalCooldown") {
        it("시작하기 전에는 0, 시작하면 남은 시간이 줄어들다 TTL 이 지나면 0") {
            val clock = MutableClock()
            val cooldown = LocalCooldown(clock)

            cooldown.remaining("import:LICHESS:magnus") shouldBe Duration.ZERO

            cooldown.start("import:LICHESS:magnus", 60.seconds)
            cooldown.remaining("import:LICHESS:magnus") shouldBe 60.seconds

            clock.advanceMillis(59_500L)
            cooldown.remaining("import:LICHESS:magnus") shouldBe 500.milliseconds

            clock.advanceMillis(500L)
            cooldown.remaining("import:LICHESS:magnus") shouldBe Duration.ZERO
        }

        it("키마다 따로 세고, 다시 시작하면 지금부터 다시 센다") {
            val clock = MutableClock()
            val cooldown = LocalCooldown(clock)

            cooldown.start("a", 10.seconds)
            cooldown.remaining("b") shouldBe Duration.ZERO

            clock.advanceMillis(8_000L)
            cooldown.start("a", 10.seconds)
            cooldown.remaining("a") shouldBe 10.seconds
        }

        it("TTL 이 0 이하이면 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> { LocalCooldown(MutableClock()).start("a", Duration.ZERO) }
        }
    }

    describe("CircuitBreaker") {
        it("연속 실패 임계치 도달 시 OPEN 되고, openDuration 후 HALF_OPEN 프로브 성공으로 CLOSED 복구된다") {
            val clock = MutableClock()
            val cb = CircuitBreaker(
                name = "test-cb",
                failureThreshold = 2,
                openDuration = 10.seconds,
                halfOpenSuccessThreshold = 1,
                clock = clock,
            )

            repeat(2) {
                shouldThrow<IllegalStateException> {
                    cb.execute(onOpen = { RuntimeException("open") }) { throw IllegalStateException("boom") }
                }
            }
            cb.state shouldBe CircuitBreaker.State.OPEN

            // OPEN 동안 즉시 차단
            val openEx = shouldThrow<RuntimeException> {
                cb.execute(onOpen = { RuntimeException("circuit-open") }) { "never" }
            }
            openEx.message shouldBe "circuit-open"

            // openDuration 경과 후 HALF_OPEN → 성공 시 CLOSED
            clock.advanceMillis(10_000L)
            cb.state shouldBe CircuitBreaker.State.HALF_OPEN

            val recovered = cb.execute(onOpen = { RuntimeException("open") }) { "ok" }
            recovered shouldBe "ok"
            cb.state shouldBe CircuitBreaker.State.CLOSED
        }

        it("recordFailure 가 false 인 예외와 CancellationException 은 서킷을 열지 않는다") {
            val cb = CircuitBreaker(name = "ignore-cb", failureThreshold = 1)

            shouldThrow<NoSuchElementException> {
                cb.execute(
                    recordFailure = { it !is NoSuchElementException },
                    onOpen = { RuntimeException("open") },
                ) { throw NoSuchElementException("404") }
            }
            cb.state shouldBe CircuitBreaker.State.CLOSED

            shouldThrow<CancellationException> {
                cb.execute(onOpen = { RuntimeException("open") }) { throw CancellationException("cancelled") }
            }
            cb.state shouldBe CircuitBreaker.State.CLOSED
        }
    }
})
