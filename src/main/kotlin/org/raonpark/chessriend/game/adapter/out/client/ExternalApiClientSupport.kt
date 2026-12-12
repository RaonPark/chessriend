package org.raonpark.chessriend.game.adapter.out.client

import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import io.netty.channel.ChannelOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.raonpark.chessriend.shared.exception.ExternalApiCircuitOpenException
import org.raonpark.chessriend.shared.exception.ExternalApiException
import org.raonpark.chessriend.shared.exception.ExternalApiRateLimitException
import org.raonpark.chessriend.shared.exception.ExternalApiUserNotFoundException
import org.raonpark.chessriend.shared.resilience.CircuitBreaker
import org.raonpark.chessriend.shared.resilience.RateLimiter
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import reactor.netty.http.client.HttpClient
import java.time.Clock
import java.time.Duration as JavaDuration
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds

private val log = KotlinLogging.logger {}

/**
 * 외부 체스 API 클라이언트 공용 복원력 실행기.
 *
 * - Netty 타임아웃이 적용된 `WebClient` 생성
 * - Outbound Rate Limiter(로컬 Caffeine / 프로덕션 Redis)로 과도한 연속 호출 사전 스로틀링
 * - 429 는 `Retry-After` 가 있고 상한 이내일 때만 그만큼 기다려 재시도, 일시적 5xx 는 지수 백오프 재시도
 * - 소스별 3-상태 서킷 브레이커 + Micrometer 메트릭 기록
 */
@Component
@EnableConfigurationProperties(ExternalApiResilienceProperties::class)
class ExternalApiClientSupport(
    private val rateLimiter: RateLimiter,
    private val props: ExternalApiResilienceProperties,
    private val meterRegistry: MeterRegistry,
    private val clock: Clock,
) {
    private val circuitBreakers = ConcurrentHashMap<String, CircuitBreaker>()

    fun createWebClient(
        baseUrl: String,
        customize: (WebClient.Builder) -> Unit = {},
    ): WebClient {
        val httpClient = HttpClient.create()
            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, props.connectTimeoutMs)
            .responseTimeout(JavaDuration.ofMillis(props.responseTimeoutMs))

        val builder = WebClient.builder()
            .baseUrl(baseUrl)
            .clientConnector(ReactorClientHttpConnector(httpClient))
        customize(builder)
        return builder.build()
    }

    /**
     * 단건 외부 API 호출을 Rate Limit → CircuitBreaker → Retry 순으로 보호해 실행한다.
     */
    suspend fun <T> execute(source: String, block: suspend () -> T): T {
        val cb = circuitBreakerFor(source)
        var attempt = 0

        while (true) {
            acquireOutboundPermit(source)
            try {
                val result = cb.execute(
                    recordFailure = { it !is ExternalApiUserNotFoundException },
                    onOpen = { ExternalApiCircuitOpenException(source) },
                ) {
                    block()
                }
                recordOutcome(source, "success")
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: ExternalApiCircuitOpenException) {
                recordOutcome(source, "circuit_open")
                throw e
            } catch (e: ExternalApiUserNotFoundException) {
                recordOutcome(source, "not_found")
                throw e
            } catch (e: ExternalApiRateLimitException) {
                recordOutcome(source, "rate_limited")
                val waitMs = retryDelayForRateLimit(e)
                if (attempt >= props.maxRetries || waitMs == null) throw e
                attempt++
                log.warn { "external API rate limited; retrying: source=$source attempt=$attempt waitMs=$waitMs" }
                delay(waitMs)
            } catch (e: ExternalApiException) {
                recordOutcome(source, "error")
                if (attempt >= props.maxRetries || !isRetryable(e)) throw e
                val waitMs = backoffMs(attempt)
                attempt++
                log.warn { "external API error; retrying: source=$source attempt=$attempt waitMs=$waitMs msg=${e.message}" }
                delay(waitMs)
            }
        }
    }

    internal fun circuitBreakerFor(source: String): CircuitBreaker =
        circuitBreakers.computeIfAbsent(source) { key ->
            val cb = CircuitBreaker(
                name = "external-api-$key",
                failureThreshold = props.circuitFailureThreshold,
                openDuration = props.circuitOpenDurationMs.milliseconds,
                clock = clock,
            )
            meterRegistry.gauge(METRIC_CIRCUIT_STATE, listOf(io.micrometer.core.instrument.Tag.of("source", key)), cb) {
                it.state.ordinal.toDouble()
            }
            cb
        }

    private suspend fun acquireOutboundPermit(source: String) {
        val maxPermits = when (source) {
            SOURCE_LICHESS -> props.lichessPermitsPerWindow
            SOURCE_CHESS_COM -> props.chessComPermitsPerWindow
            else -> props.lichessPermitsPerWindow
        }
        val window = props.rateLimitWindowMs.milliseconds
        val limitKey = "external-api:$source"
        val maxWaitMs = props.maxRetryAfterSeconds * 1_000L
        var waitedMs = 0L

        while (true) {
            val decision = rateLimiter.tryAcquire(limitKey, maxPermits, window)
            if (decision.allowed) return

            val nextWait = decision.retryAfterMillis.coerceAtLeast(1L)
            if (waitedMs + nextWait > maxWaitMs) {
                recordOutcome(source, "outbound_throttled")
                throw ExternalApiRateLimitException(source, (nextWait / 1_000L).coerceAtLeast(1L))
            }
            log.debug { "outbound rate limit reached; pacing request: source=$source waitMs=$nextWait" }
            delay(nextWait)
            waitedMs += nextWait
        }
    }

    /**
     * 429 재시도 대기 시간. 서버가 `Retry-After` 로 기다릴 시간을 알려 줄 때만 재시도한다.
     * 리체스는 헤더 없이 "대개 1분 기다리면 된다, 요청은 한 번에 하나만"(공식 API 문서)이라,
     * 짧은 백오프로 다시 두드리면 제한이 오히려 길어질 수 있다.
     */
    private fun retryDelayForRateLimit(ex: ExternalApiRateLimitException): Long? {
        val retryAfterSec = ex.retryAfterSeconds ?: return null
        if (retryAfterSec > props.maxRetryAfterSeconds) return null
        return (retryAfterSec * 1_000L).coerceAtLeast(props.initialBackoffMs)
    }

    private fun backoffMs(attempt: Int): Long {
        val multiplier = 1L shl min(attempt, 6)
        return props.initialBackoffMs * multiplier
    }

    private fun isRetryable(ex: ExternalApiException): Boolean {
        val msg = ex.message.orEmpty()
        // 4xx 클라이언트 오류(429 제외)는 재시도해도 결과가 같으므로 제외
        return !Regex("\\b4\\d\\d\\b").containsMatchIn(msg)
    }

    private fun recordOutcome(source: String, outcome: String) {
        meterRegistry.counter(METRIC_REQUESTS, "source", source, "outcome", outcome).increment()
    }

    companion object {
        const val SOURCE_LICHESS = "lichess"
        const val SOURCE_CHESS_COM = "chess.com"
        const val METRIC_REQUESTS = "chessriend.external.api.requests"
        const val METRIC_CIRCUIT_STATE = "chessriend.external.api.circuit.state"
    }
}
