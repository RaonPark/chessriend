package org.raonpark.chessriend.game.adapter.out.engine

import io.github.oshai.kotlinlogging.KotlinLogging
import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleRules
import org.raonpark.chessriend.game.port.out.CandidateEngine
import org.springframework.beans.factory.DisposableBean
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

private val log = KotlinLogging.logger {}

/**
 * 내 실수 퍼즐 생성 엔진 설정 (`chess.puzzle.mistake`).
 *
 * - [depth]: 후보 평가 깊이
 * - [multiPv]: 평가하는 후보 수
 * - [maxTimeMs]: 장면 하나의 시간 상한. 넘으면 그때까지 끝난 깊이의 결과를 쓴다
 * - [threads]/[hashMb]: 전용 프로세스의 UCI 옵션
 */
@ConfigurationProperties(prefix = "chess.puzzle.mistake")
data class MistakePuzzleEngineProperties(
    val depth: Int = 30,
    val multiPv: Int = MistakePuzzleRules.CANDIDATE_COUNT,
    val maxTimeMs: Long = 300_000,
    val threads: Int = 1,
    val hashMb: Int = 256,
)

/**
 * [CandidateEngine] 의 Stockfish 구현 — 퍼즐 생성 전용 프로세스 1개.
 *
 * 게임 분석 풀([StockfishEnginePool])과 따로 둬서, 장면마다 몇 분씩 걸리는 깊은 평가가 게임 분석을 막지 않게 한다.
 * 프로세스는 처음 쓸 때 띄우고, 한 번에 한 장면만 평가한다. 오류가 나면 버리고 다음 요청에서 새로 띄운다.
 */
@Component
@EnableConfigurationProperties(MistakePuzzleEngineProperties::class)
class StockfishCandidateEngineAdapter(
    private val engineProps: ChessEngineProperties,
    private val props: MistakePuzzleEngineProperties,
    private val processFactory: EngineProcessFactory,
    private val meterRegistry: MeterRegistry,
) : CandidateEngine, DisposableBean {

    private val mutex = Mutex()
    private var process: EngineProcess? = null

    override suspend fun analyze(fen: String): CandidateAnalysis = mutex.withLock {
        val proc = process?.takeIf { it.isAlive } ?: start()
        val startNanos = System.nanoTime()
        try {
            proc.analyzeLines(fen, props.depth, props.maxTimeMs)
                .also { if (it.depth < props.depth) log.info { "candidate search stopped early: depth=${it.depth} fen=$fen" } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 프로세스 상태를 알 수 없으니 버린다 — 다음 요청에서 새로 띄운다
            discard()
            throw e
        } finally {
            meterRegistry.timer(StockfishEngineAdapter.METRIC_EVAL_DURATION, "mode", "candidates")
                .record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS)
        }
    }

    private suspend fun start(): EngineProcess {
        discard()
        val started = withContext(Dispatchers.IO) {
            processFactory.start(
                engineProps.copy(threads = props.threads, hashMb = props.hashMb, multiPv = props.multiPv),
            )
        }
        process = started
        return started
    }

    private fun discard() {
        process?.let { runCatching { it.close() } }
        process = null
    }

    override fun destroy() {
        discard()
    }
}
