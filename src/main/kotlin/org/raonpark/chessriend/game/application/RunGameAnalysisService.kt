package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import org.raonpark.chessriend.game.adapter.out.engine.ChessEngineProperties
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.analysis.AnalysisProgress
import org.raonpark.chessriend.game.domain.analysis.GameAnalyzer
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.port.`in`.RunGameAnalysisUseCase
import org.raonpark.chessriend.game.port.`in`.SchedulePuzzleGenerationUseCase
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.exception.GameNotFoundException
import org.springframework.beans.factory.DisposableBean
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

private val log = KotlinLogging.logger {}

/**
 * 게임 전체 분석 오케스트레이션:
 * 1) 게임 조회 → 2) SAN 재생으로 FEN 재구성 → 3) 각 포지션 엔진 평가(진행률 emit) →
 * 4) 희생 컨텍스트 + 분류 계산 → 5) 저장 → 6) 퍼즐 생성 예약(백그라운드) → 7) 완료 emit.
 *
 * **Single-flight 합치기**: 같은 `gameId` 에 대한 동시 분석 요청은 진행 중인 분석을 공유한다.
 * 여러 탭이나 중복 클릭으로 엔진이 같은 게임을 두 번 돌리는 낭비를 막고,
 * 마지막 구독자가 연결을 끊었을 때만 실제 엔진 작업을 취소한다.
 */
@Service
class RunGameAnalysisService(
    private val gameRepository: GameRepository,
    private val chessEngine: ChessEngine,
    private val chessRules: ChessRules,
    private val gameAnalysisRepository: GameAnalysisRepository,
    private val engineProperties: ChessEngineProperties,
    private val schedulePuzzleGenerationUseCase: SchedulePuzzleGenerationUseCase,
) : RunGameAnalysisUseCase, DisposableBean {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("game-analysis"))
    private val inFlight = ConcurrentHashMap<Long, InFlightAnalysis>()

    private sealed interface FlightEvent {
        data class Item(val progress: AnalysisProgress) : FlightEvent
        data class Failed(val cause: Throwable) : FlightEvent
    }

    private inner class InFlightAnalysis(val gameId: Long) {
        private val lock = Any()
        private val listeners = LinkedHashSet<Channel<FlightEvent>>()
        private var lastProgress: AnalysisProgress.Progress? = null
        /** 완료·실패했거나 취소가 정해져서 더는 구독을 받지 않는 상태. */
        private var closed = false
        private var started = false

        val job: Job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                executeAnalysis(gameId) { progress ->
                    publish(FlightEvent.Item(progress))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                publish(FlightEvent.Failed(e))
            }
        }

        /** 구독자를 등록하고 필요 시 분석 코루틴을 시작한다. 이미 끝났거나 취소가 정해진 인스턴스면 `null` 반환. */
        fun subscribe(): Channel<FlightEvent>? {
            val channel = Channel<FlightEvent>(Channel.UNLIMITED)
            val shouldStart: Boolean
            synchronized(lock) {
                if (closed) return null
                lastProgress?.let { channel.trySend(FlightEvent.Item(it)) }
                listeners.add(channel)
                shouldStart = !started
                started = true
            }
            if (shouldStart) {
                // 어떻게 끝나든(취소·서버 종료로 시작 전에 끝난 경우 포함) 남은 구독자를 닫아, 결과를 영원히 기다리지 않게 한다.
                // computeIfAbsent 안에서 도는 생성자가 아니라 여기서 걸어야, 이미 끝난 Job 이라 바로 불려도 맵을 건드릴 수 있다.
                job.invokeOnCompletion {
                    inFlight.remove(gameId, this@InFlightAnalysis)
                    closeAll()
                }
                job.start()
            }
            return channel
        }

        fun unsubscribe(channel: Channel<FlightEvent>) {
            val shouldCancel: Boolean
            synchronized(lock) {
                listeners.remove(channel)
                channel.close()
                // 취소를 정하는 것과 새 구독을 막는 것을 한 락 안에서 한다.
                // 락을 놓은 뒤 들어온 구독이 곧 취소될 작업에 붙으면, 그 요청은 결과를 영원히 기다린다.
                shouldCancel = listeners.isEmpty() && !closed
                if (shouldCancel) closed = true
            }
            if (shouldCancel) {
                inFlight.remove(gameId, this)
                job.cancel()
            }
        }

        private fun publish(event: FlightEvent) {
            val isTerminal = event is FlightEvent.Failed ||
                (event is FlightEvent.Item && event.progress is AnalysisProgress.Completed)

            synchronized(lock) {
                if (closed) return
                if (event is FlightEvent.Item && event.progress is AnalysisProgress.Progress) {
                    lastProgress = event.progress
                }
                if (isTerminal) {
                    closed = true
                }
                for (listener in listeners) {
                    listener.trySend(event)
                    if (isTerminal) listener.close()
                }
            }
        }

        private fun closeAll() {
            synchronized(lock) {
                closed = true
                listeners.forEach { it.close() }
                listeners.clear()
            }
        }
    }

    override fun runAnalysis(gameId: Long): Flow<AnalysisProgress> = flow {
        val (flight, channel) = acquireFlight(gameId)
        try {
            for (event in channel) {
                when (event) {
                    is FlightEvent.Item -> emit(event.progress)
                    is FlightEvent.Failed -> throw event.cause
                }
            }
        } finally {
            flight.unsubscribe(channel)
        }
    }

    private fun acquireFlight(gameId: Long): Pair<InFlightAnalysis, Channel<FlightEvent>> {
        while (true) {
            val flight = inFlight.computeIfAbsent(gameId) { InFlightAnalysis(it) }
            val channel = flight.subscribe()
            if (channel != null) return flight to channel
            // 막 끝났거나 취소가 정해진 flight 가 아직 맵에서 빠지기 전이면 제거 후 새로 생성
            inFlight.remove(gameId, flight)
        }
    }

    private suspend fun executeAnalysis(
        gameId: Long,
        onProgress: (AnalysisProgress) -> Unit,
    ) {
        val game = gameRepository.findById(gameId) ?: throw GameNotFoundException(gameId)
        val depth = engineProperties.depth

        val sans = game.moves.map { it.san }
        val fens = chessRules.reconstructFens(sans)
        val total = fens.size
        if (fens.size < sans.size + 1) {
            log.warn { "SAN replay was partial: gameId=$gameId fens=${fens.size} moves=${sans.size}" }
        }

        // 포지션별 MultiPV 결과(1·2순위 + 최선수). 1순위 점수는 기존 분류에, 2순위는 유일수 판정에 쓴다.
        val engineLines = ArrayList<PositionEval>(total)
        for ((i, fen) in fens.withIndex()) {
            currentCoroutineContext().ensureActive()
            engineLines += chessEngine.evaluate(fen, depth)
            onProgress(AnalysisProgress.Progress(current = i + 1, total = total))
        }
        val positionEvals: List<EvalScore> = engineLines.map { it.best }

        // 희생 컨텍스트는 각 수의 직전 포지션(fens[i])에서 재판정 (프론트 extractMoveContext 와 동일)
        val contexts = game.moves.indices.map { i ->
            fens.getOrNull(i)?.let { fen -> chessRules.analyzeMove(fen, sans[i]) }
        }
        val evaluations = GameAnalyzer.computeClassifications(positionEvals, game.moves, contexts, engineLines)

        val analysis = GameAnalysisData(
            evaluations = evaluations,
            depth = depth,
            analyzedAt = Instant.now().toString(),
        )
        gameAnalysisRepository.save(gameId, analysis)
        log.info { "game analysis computed: gameId=$gameId depth=$depth evals=${evaluations.size}" }
        // 전술 퍼즐은 엔진을 더 돌려야 해서 백그라운드로 — 완료 응답을 기다리게 하지 않는다
        schedulePuzzleGenerationUseCase.schedule(gameId)

        onProgress(AnalysisProgress.Completed(analysis))
    }

    override fun destroy() {
        scope.cancel()
        inFlight.clear()
    }
}
