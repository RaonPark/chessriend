package org.raonpark.chessriend.shared.resilience

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import java.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val log = KotlinLogging.logger {}

/**
 * 코루틴 친화적 3-상태(CLOSED → OPEN → HALF_OPEN) 서킷 브레이커.
 *
 * - [failureThreshold] 회 연속 실패 시 [State.OPEN] 으로 전환하여 [openDuration] 동안 호출을 즉시 차단한다.
 * - [openDuration] 경과 후 [State.HALF_OPEN] 으로 전환해 프로브 요청 1건을 허용하고,
 *   [halfOpenSuccessThreshold] 회 연속 성공 시 [State.CLOSED] 로 복구한다.
 * - [CancellationException] 은 실패로 집계하지 않고 그대로 재전파한다.
 */
class CircuitBreaker(
    val name: String,
    private val failureThreshold: Int = DEFAULT_FAILURE_THRESHOLD,
    private val openDuration: Duration = DEFAULT_OPEN_DURATION,
    private val halfOpenSuccessThreshold: Int = DEFAULT_HALF_OPEN_SUCCESS_THRESHOLD,
    private val clock: Clock = Clock.systemUTC(),
) {
    enum class State {
        CLOSED,
        OPEN,
        HALF_OPEN,
    }

    private val lock = Any()
    private var currentState: State = State.CLOSED
    private var consecutiveFailures: Int = 0
    private var halfOpenSuccesses: Int = 0
    private var openedAtMillis: Long = 0L
    private var halfOpenInFlight: Boolean = false

    val state: State
        get() = synchronized(lock) {
            refreshStateIfExpired(clock.millis())
            currentState
        }

    /**
     * 호출을 서킷 브레이커로 보호한다.
     *
     * @param recordFailure 어떤 예외를 장애로 간주할지 판별 (예: 404 NotFound 는 장애가 아님)
     * @param onOpen 서킷이 열려 차단될 때 던질 예외 생성기
     */
    suspend fun <T> execute(
        recordFailure: (Throwable) -> Boolean = { true },
        onOpen: () -> RuntimeException,
        block: suspend () -> T,
    ): T {
        val permittedAsHalfOpen = acquirePermission()
            ?: throw onOpen()

        return try {
            val result = block()
            onSuccess(permittedAsHalfOpen)
            result
        } catch (e: CancellationException) {
            if (permittedAsHalfOpen) releaseHalfOpenProbe()
            throw e
        } catch (e: Throwable) {
            if (recordFailure(e)) {
                onFailure(permittedAsHalfOpen)
            } else {
                // 404 같은 정상 도메인 응답은 서킷 장애로 보지 않고 반열림 슬롯만 반환
                if (permittedAsHalfOpen) onSuccess(true)
            }
            throw e
        }
    }

    private fun acquirePermission(): Boolean? = synchronized(lock) {
        val now = clock.millis()
        refreshStateIfExpired(now)
        when (currentState) {
            State.CLOSED -> false
            State.OPEN -> null
            State.HALF_OPEN -> {
                if (halfOpenInFlight) {
                    null
                } else {
                    halfOpenInFlight = true
                    true
                }
            }
        }
    }

    private fun onSuccess(wasHalfOpen: Boolean) = synchronized(lock) {
        if (wasHalfOpen) {
            halfOpenInFlight = false
            halfOpenSuccesses++
            if (halfOpenSuccesses >= halfOpenSuccessThreshold) {
                transitionTo(State.CLOSED)
            }
        } else {
            consecutiveFailures = 0
        }
    }

    private fun onFailure(wasHalfOpen: Boolean) {
        synchronized(lock) {
            if (wasHalfOpen) {
                halfOpenInFlight = false
                transitionTo(State.OPEN)
                return
            }
            consecutiveFailures++
            if (consecutiveFailures >= failureThreshold) {
                transitionTo(State.OPEN)
            }
        }
    }

    private fun releaseHalfOpenProbe() = synchronized(lock) {
        halfOpenInFlight = false
    }

    private fun refreshStateIfExpired(now: Long) {
        if (currentState == State.OPEN && now - openedAtMillis >= openDuration.inWholeMilliseconds) {
            transitionTo(State.HALF_OPEN)
        }
    }

    private fun transitionTo(next: State) {
        val prev = currentState
        currentState = next
        when (next) {
            State.CLOSED -> {
                consecutiveFailures = 0
                halfOpenSuccesses = 0
                halfOpenInFlight = false
            }
            State.OPEN -> {
                openedAtMillis = clock.millis()
                halfOpenSuccesses = 0
                halfOpenInFlight = false
            }
            State.HALF_OPEN -> {
                halfOpenSuccesses = 0
                halfOpenInFlight = false
            }
        }
        if (prev != next) {
            log.warn { "circuit breaker transition: name=$name $prev -> $next" }
        }
    }

    companion object {
        const val DEFAULT_FAILURE_THRESHOLD = 5
        val DEFAULT_OPEN_DURATION: Duration = 30.seconds
        const val DEFAULT_HALF_OPEN_SUCCESS_THRESHOLD = 1
    }
}
