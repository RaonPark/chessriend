package org.raonpark.chessriend.game.adapter.out.engine

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis
import org.raonpark.chessriend.shared.exception.EngineTimeoutException
import org.raonpark.chessriend.shared.exception.EngineUnavailableException
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private val log = KotlinLogging.logger {}

/**
 * 단일 Stockfish UCI 프로세스 래퍼. 한 번에 한 탐색만 수행한다(상호 배제는 [StockfishEnginePool] 담당).
 *
 * - 모든 blocking stdin/stdout I/O 는 호출부에서 [Dispatchers.IO] 위에서만 수행된다.
 * - 시간 초과나 코루틴 취소 때 프로세스를 즉시 죽이지 않고 `stop` 을 보내 현재 탐색만 중단한다.
 *   유예 시간([stopGraceTimeoutMs]) 안에 `bestmove` 가 오지 않으면 그때만 `destroy` 한다.
 */
class UciStockfishProcess private constructor(
    private val process: Process,
    private val writer: BufferedWriter,
    private val reader: BufferedReader,
    private val stopGraceTimeoutMs: Long,
) : EngineProcess {
    private val writeLock = Any()

    override val isAlive: Boolean get() = process.isAlive

    /**
     * 한 포지션을 [depth] 까지 분석. [timeoutMs] 초과 시 `stop` 으로 조기 종료하고 그때까지의 최선 평가를
     * `completed = false` 로 반환.
     * 점수 라인을 한 번도 못 받으면 [EngineTimeoutException].
     * 프로세스가 죽으면 [EngineUnavailableException].
     * [searchMoves] 가 있으면 그 수들 중에서만 고른다(UCI `searchmoves`).
     */
    override suspend fun evaluate(
        fen: String,
        depth: Int,
        timeoutMs: Long,
        searchMoves: List<String>,
    ): EngineSearchResult {
        val go = if (searchMoves.isEmpty()) "go depth $depth" else "go depth $depth searchmoves ${searchMoves.joinToString(" ")}"
        val (eval, completed) = search(fen, go, timeoutMs) { lines ->
            UciParser.extractPositionEval(lines, fen) ?: throw EngineTimeoutException("No evaluation produced for position")
        }
        return EngineSearchResult(eval = eval, completed = completed)
    }

    /**
     * 후보 수 여러 개(MultiPV — [start] 때 정한 수)와 각 수순을 [depth] 까지 평가한다.
     * [timeoutMs] 초과 시 `stop` 으로 조기 종료하고, 모든 순위가 나온 가장 깊은 깊이의 결과를 돌려준다.
     */
    override suspend fun analyzeLines(fen: String, depth: Int, timeoutMs: Long): CandidateAnalysis =
        search(fen, "go depth $depth", timeoutMs) { lines ->
            UciParser.extractCandidates(lines, fen) ?: throw EngineTimeoutException("No candidate lines produced for position")
        }.first

    /**
     * [fen] 에서 [go] 로 탐색하고 `bestmove` 까지의 줄을 [parse] 한다. 두 번째 값은 요청한 깊이까지 끝냈는지
     * (시간 초과·취소로 `stop` 을 보냈으면 false).
     */
    private suspend fun <T> search(
        fen: String,
        go: String,
        timeoutMs: Long,
        parse: (List<String>) -> T,
    ): Pair<T, Boolean> = withContext(Dispatchers.IO) {
        send("position fen $fen")
        send(go)

        val finished = AtomicBoolean(false)
        val stopRequested = AtomicBoolean(false)
        val forceKillTask = AtomicReference<ScheduledFuture<*>?>(null)

        // 워치독: 시간 초과(delay 가 끝남)와 코루틴 취소(delay 가 CancellationException) 모두 finally 에서 stop 을 보낸다.
        // 본문이 blocking readLine 에 막혀 있는 동안에는 이 코루틴의 Job 이 완료되지 않아 invokeOnCompletion 이 불리지 않는다.
        // 자식 코루틴은 부모가 취소되는 즉시 취소되므로 그 finally 를 쓴다.
        val watchdog = launch {
            try {
                delay(timeoutMs)
                log.warn { "engine search exceeded ${timeoutMs}ms; sending stop" }
            } finally {
                if (!finished.get()) {
                    stopRequested.set(true)
                    forceKillTask.set(requestStop(finished))
                }
            }
        }

        try {
            val lines = readUntilBestMove()
            finished.set(true)
            currentCoroutineContext().ensureActive()
            parse(lines) to !stopRequested.get()
        } finally {
            finished.set(true)
            watchdog.cancel()
            forceKillTask.get()?.cancel(false)
        }
    }

    /**
     * 탐색 중단을 요청한다. 유예 시간([stopGraceTimeoutMs]) 안에 `bestmove` 가 오지 않으면 그때만 강제 종료해
     * blocking readLine 을 풀어 준다(그러면 풀이 새 프로세스로 교체한다).
     */
    private fun requestStop(finished: AtomicBoolean): ScheduledFuture<*>? {
        try {
            send("stop")
        } catch (e: IOException) {
            log.warn(e) { "failed to send stop; destroying process" }
            process.destroy()
            return null
        }
        return cancelGraceScheduler.schedule({
            if (!finished.get()) {
                log.warn { "engine did not stop within ${stopGraceTimeoutMs}ms; destroying process" }
                process.destroy()
            }
        }, stopGraceTimeoutMs, TimeUnit.MILLISECONDS)
    }

    override suspend fun ensureReady(timeoutMs: Long): Boolean {
        if (!isAlive) return false
        return withContext(Dispatchers.IO) {
            val ready = AtomicBoolean(false)
            val killTimer = cancelGraceScheduler.schedule({
                if (!ready.get()) {
                    log.warn { "engine did not reply readyok within ${timeoutMs}ms; destroying process" }
                    process.destroy()
                }
            }, timeoutMs, TimeUnit.MILLISECONDS)

            try {
                send("isready")
                readUntil("readyok")
                ready.set(true)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn(e) { "engine readiness check failed" }
                false
            } finally {
                ready.set(true)
                killTimer.cancel(false)
            }
        }
    }

    /** `bestmove` 가 올 때까지 모든 줄을 모은다 — 평가는 다 모은 뒤 한 번에 추출한다 */
    private fun readUntilBestMove(): List<String> {
        val lines = ArrayList<String>()
        while (true) {
            val line = reader.readLine() ?: run {
                throw EngineUnavailableException("Stockfish process terminated unexpectedly")
            }
            lines += line
            if (line.startsWith("bestmove")) break
        }
        return lines
    }

    private fun send(command: String) = synchronized(writeLock) {
        writer.write(command)
        writer.newLine()
        writer.flush()
    }

    private fun readUntil(token: String) {
        while (true) {
            val line = reader.readLine()
                ?: throw EngineUnavailableException("Stockfish died during handshake (expected '$token')")
            if (line.trim() == token) return
        }
    }

    override fun close() {
        runCatching { send("quit") }.throwCancellation()
        runCatching { process.destroy() }.throwCancellation()
    }

    companion object {
        private val cancelGraceScheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "stockfish-stop-grace").apply { isDaemon = true }
        }

        /** 프로세스를 띄우고 UCI 핸드셰이크 + 옵션 설정까지 마친 인스턴스를 반환. blocking — IO 디스패처에서 호출. */
        fun start(props: ChessEngineProperties): UciStockfishProcess {
            val process = try {
                ProcessBuilder(props.path).redirectErrorStream(false).start()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                throw EngineUnavailableException("Failed to start Stockfish at '${props.path}'", e)
            }
            val instance = UciStockfishProcess(
                process = process,
                writer = process.outputStream.bufferedWriter(),
                reader = process.inputStream.bufferedReader(),
                stopGraceTimeoutMs = props.stopGraceTimeoutMs,
            )
            instance.send("uci")
            instance.readUntil("uciok")
            instance.send("setoption name Threads value ${props.threads}")
            instance.send("setoption name Hash value ${props.hashMb}")
            instance.send("setoption name MultiPV value ${props.multiPv}")
            instance.send("isready")
            instance.readUntil("readyok")
            log.info {
                "Stockfish process started: ${props.path} " +
                    "(threads=${props.threads}, hash=${props.hashMb}MB, multiPv=${props.multiPv})"
            }
            return instance
        }
    }
}

private fun Result<*>.throwCancellation() {
    exceptionOrNull()?.let { if (it is CancellationException) throw it }
}
