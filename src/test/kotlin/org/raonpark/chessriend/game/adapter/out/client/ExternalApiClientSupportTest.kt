package org.raonpark.chessriend.game.adapter.out.client

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.raonpark.chessriend.shared.exception.ExternalApiCircuitOpenException
import org.raonpark.chessriend.shared.exception.ExternalApiException
import org.raonpark.chessriend.shared.exception.ExternalApiRateLimitException
import org.raonpark.chessriend.shared.exception.ExternalApiUserNotFoundException
import org.raonpark.chessriend.shared.resilience.LocalRateLimiter
import java.time.Clock
import java.util.concurrent.atomic.AtomicInteger

class ExternalApiClientSupportTest : DescribeSpec({

    fun support(
        maxRetries: Int = 2,
        initialBackoffMs: Long = 10,
        maxRetryAfterSeconds: Long = 2,
        circuitFailureThreshold: Int = 3,
        permitsPerWindow: Int = 100,
    ): Pair<ExternalApiClientSupport, SimpleMeterRegistry> {
        val registry = SimpleMeterRegistry()
        val props = ExternalApiResilienceProperties(
            maxRetries = maxRetries,
            initialBackoffMs = initialBackoffMs,
            maxRetryAfterSeconds = maxRetryAfterSeconds,
            rateLimitWindowMs = 100,
            lichessPermitsPerWindow = permitsPerWindow,
            chessComPermitsPerWindow = permitsPerWindow,
            circuitFailureThreshold = circuitFailureThreshold,
            circuitOpenDurationMs = 60_000,
        )
        return ExternalApiClientSupport(LocalRateLimiter(), props, registry, Clock.systemUTC()) to registry
    }

    describe("ExternalApiClientSupport") {
        it("일시적 429(Retry-After 이내) 이후 재시도해 성공한다") {
            val (sup, registry) = support(maxRetries = 2, initialBackoffMs = 5, maxRetryAfterSeconds = 2)
            val calls = AtomicInteger(0)

            val result = sup.execute(ExternalApiClientSupport.SOURCE_LICHESS) {
                if (calls.incrementAndGet() == 1) {
                    throw ExternalApiRateLimitException("lichess", retryAfterSeconds = 0)
                }
                "ok"
            }

            result shouldBe "ok"
            calls.get() shouldBe 2
            registry.counter(ExternalApiClientSupport.METRIC_REQUESTS, "source", "lichess", "outcome", "rate_limited").count() shouldBe 1.0
            registry.counter(ExternalApiClientSupport.METRIC_REQUESTS, "source", "lichess", "outcome", "success").count() shouldBe 1.0
        }

        it("Retry-After 가 상한(maxRetryAfterSeconds)을 넘으면 기다리지 않고 즉시 실패한다") {
            val (sup, _) = support(maxRetries = 2, maxRetryAfterSeconds = 2)
            val calls = AtomicInteger(0)

            shouldThrow<ExternalApiRateLimitException> {
                sup.execute(ExternalApiClientSupport.SOURCE_LICHESS) {
                    calls.incrementAndGet()
                    throw ExternalApiRateLimitException("lichess", retryAfterSeconds = 60)
                }
            }

            calls.get() shouldBe 1
        }

        it("Retry-After 없는 429는 다시 시도하지 않는다 — 리체스는 헤더 없이 1분 기다리라고만 한다") {
            val (sup, _) = support(maxRetries = 2, initialBackoffMs = 5)
            val calls = AtomicInteger(0)

            shouldThrow<ExternalApiRateLimitException> {
                sup.execute(ExternalApiClientSupport.SOURCE_LICHESS) {
                    calls.incrementAndGet()
                    throw ExternalApiRateLimitException("lichess")
                }
            }

            calls.get() shouldBe 1
        }

        it("404 사용자 없음은 재시도하지 않고 서킷 브레이커도 열지 않는다") {
            val (sup, _) = support(maxRetries = 2, circuitFailureThreshold = 1)
            val calls = AtomicInteger(0)

            shouldThrow<ExternalApiUserNotFoundException> {
                sup.execute(ExternalApiClientSupport.SOURCE_CHESS_COM) {
                    calls.incrementAndGet()
                    throw ExternalApiUserNotFoundException("chess.com", "nobody")
                }
            }

            calls.get() shouldBe 1
            // 서킷이 열리지 않았으므로 다음 정상 호출 성공
            sup.execute(ExternalApiClientSupport.SOURCE_CHESS_COM) { "still-closed" } shouldBe "still-closed"
        }

        it("5xx 오류가 임계치만큼 누적되면 서킷 브레이커가 열려 ExternalApiCircuitOpenException 을 던진다") {
            val (sup, registry) = support(maxRetries = 0, circuitFailureThreshold = 2)

            repeat(2) {
                shouldThrow<ExternalApiException> {
                    sup.execute(ExternalApiClientSupport.SOURCE_CHESS_COM) {
                        throw ExternalApiException("chess.com API error: 503")
                    }
                }
            }

            shouldThrow<ExternalApiCircuitOpenException> {
                sup.execute(ExternalApiClientSupport.SOURCE_CHESS_COM) { "blocked" }
            }
            registry.counter(ExternalApiClientSupport.METRIC_REQUESTS, "source", "chess.com", "outcome", "circuit_open").count() shouldBe 1.0
        }
    }
})
