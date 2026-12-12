package org.raonpark.chessriend.game.adapter.out.engine

import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.raonpark.chessriend.shared.exception.EngineBusyException
import org.springframework.beans.factory.DisposableBean
import org.springframework.stereotype.Component
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private val log = KotlinLogging.logger {}

/**
 * Stockfish 프로세스 풀. 프로세스를 미리 띄워 재사용한다(요청마다 spawn 금지).
 *
 * - 채널 용량 = `poolSize` → 한 프로세스는 동시에 한 코루틴에게만 대여(채널 자체가 상호 배제).
 * - **지연 초기화**: 첫 [borrow] 시점에 프로세스를 띄운다. 따라서 stockfish 미설치 환경(테스트/CI)에서
 *   앱 기동이 실패하지 않는다(분석을 실제로 호출할 때만 엔진이 필요).
 * - **Bulkhead / 대기 타임아웃**: 동시 대기 수가 `maxWaitingRequests` 를 넘거나 `acquireTimeoutMs` 안에
 *   프로세스를 빌리지 못하면 즉시 [EngineBusyException](HTTP 503)으로 빠르게 실패한다.
 * - **복구 및 재사용**: 취소/예외 발생 시 `isready` 로 상태를 점검해 살아 있으면 재사용하고,
 *   죽었거나 응답하지 않을 때만 새 프로세스로 교체한다.
 */
@Component
class StockfishEnginePool(
    private val props: ChessEngineProperties,
    private val meterRegistry: MeterRegistry,
    private val processFactory: EngineProcessFactory,
) : DisposableBean {

    private val initMutex = Mutex()
    @Volatile private var channel: Channel<EngineProcess>? = null
    private val live = CopyOnWriteArrayList<EngineProcess>()
    private val waitingCount = AtomicInteger(0)

    init {
        meterRegistry.gauge(METRIC_POOL_WAITING, waitingCount) { it.get().toDouble() }
    }

    private suspend fun pool(): Channel<EngineProcess> {
        channel?.let { return it }
        return initMutex.withLock {
            channel ?: run {
                val ch = Channel<EngineProcess>(props.poolSize)
                repeat(props.poolSize) {
                    val p = withContext(Dispatchers.IO) { processFactory.start(props) }
                    live += p
                    ch.trySend(p)
                }
                log.info { "Stockfish pool initialized: size=${props.poolSize}" }
                channel = ch
                ch
            }
        }
    }

    suspend fun <T> borrow(block: suspend (EngineProcess) -> T): T {
        val currentWaiting = waitingCount.incrementAndGet()
        if (currentWaiting > props.maxWaitingRequests) {
            waitingCount.decrementAndGet()
            meterRegistry.counter(METRIC_POOL_REJECTED, "reason", "queue_full").increment()
            throw EngineBusyException("Engine queue is full (maxWaiting=${props.maxWaitingRequests})")
        }

        val waitStartNanos = System.nanoTime()
        var proc: EngineProcess? = null
        val ch: Channel<EngineProcess>
        try {
            ch = pool()
            proc = withTimeoutOrNull(props.acquireTimeoutMs) { ch.receive() }
        } finally {
            waitingCount.decrementAndGet()
            meterRegistry.timer(METRIC_POOL_WAIT)
                .record(System.nanoTime() - waitStartNanos, TimeUnit.NANOSECONDS)
        }

        if (proc == null) {
            meterRegistry.counter(METRIC_POOL_REJECTED, "reason", "acquire_timeout").increment()
            throw EngineBusyException("Timed out waiting for Stockfish engine (${props.acquireTimeoutMs}ms)")
        }

        var hadError = false
        val borrowed = proc
        try {
            return block(borrowed)
        } catch (e: Throwable) {
            hadError = true
            throw e
        } finally {
            withContext(NonCancellable) {
                val reusable = borrowed.isAlive && (!hadError || borrowed.ensureReady(props.stopGraceTimeoutMs))
                val returnProc = if (reusable) {
                    borrowed
                } else {
                    log.warn { "engine process not reusable on return; respawning" }
                    meterRegistry.counter(METRIC_RESPAWN).increment()
                    live.remove(borrowed)
                    withContext(Dispatchers.IO) { runCatching { borrowed.close() }.throwCancellation() }
                    val respawned = withContext(Dispatchers.IO) { processFactory.start(props) }
                    live += respawned
                    respawned
                }
                if (!ch.trySend(returnProc).isSuccess) {
                    live.remove(returnProc)
                    withContext(Dispatchers.IO) { runCatching { returnProc.close() }.throwCancellation() }
                }
            }
        }
    }

    override fun destroy() {
        channel?.close()
        live.forEach { runCatching { it.close() }.throwCancellation() }
        live.clear()
        log.info { "Stockfish pool destroyed" }
    }

    companion object {
        const val METRIC_POOL_WAITING = "chessriend.engine.pool.waiting"
        const val METRIC_POOL_WAIT = "chessriend.engine.pool.wait"
        const val METRIC_POOL_REJECTED = "chessriend.engine.pool.rejected"
        const val METRIC_RESPAWN = "chessriend.engine.respawn"
    }
}

private fun Result<*>.throwCancellation() {
    exceptionOrNull()?.let { if (it is CancellationException) throw it }
}
