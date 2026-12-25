package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.port.`in`.GenerateMistakePuzzlesUseCase
import org.raonpark.chessriend.game.port.`in`.GeneratePuzzlesUseCase
import org.raonpark.chessriend.game.port.`in`.SchedulePuzzleGenerationUseCase
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.springframework.beans.factory.DisposableBean
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

private val log = KotlinLogging.logger {}

/**
 * 퍼즐 생성 백그라운드 워커.
 *
 * - 분석이 저장되면 [schedule] 로 게임을 큐에 넣고 즉시 반환한다 → 분석 완료 응답이 늦어지지 않는다.
 * - 퍼즐 종류([PuzzleMode])마다 큐가 따로 있고, 각 큐는 **한 번에 한 게임씩** 처리한다.
 *   - 전술: 게임 분석과 같은 엔진 풀(기본 2개) 중 하나만 써서 다른 게임 분석을 막지 않는다.
 *   - 내 실수: 퍼즐 생성 전용 엔진으로 장면마다 몇 분씩 걸린다. 큐가 따로라 이게 밀려 있어도 전술 퍼즐은 기다리지 않는다.
 * - 서버가 뜨면(`chess.puzzle.backfill-on-startup`, 기본 true) 분석은 있지만 그 종류의 생성 표시가 없는 게임을 모두 예약한다.
 *   (그 종류가 생기기 전에 분석된 게임 + 생성 중 서버가 꺼졌던 게임)
 * - 실패(엔진 오류 등)는 로그만 남긴다. 완료 표시가 없으니 다음 서버 시작 때 다시 시도된다.
 */
@Component
class PuzzleGenerationWorker(
    generatePuzzlesUseCase: GeneratePuzzlesUseCase,
    generateMistakePuzzlesUseCase: GenerateMistakePuzzlesUseCase,
    private val puzzleRepository: PuzzleRepository,
    @param:Value("\${chess.puzzle.backfill-on-startup:true}") private val backfillOnStartup: Boolean,
) : SchedulePuzzleGenerationUseCase, DisposableBean {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("puzzle-generation"))

    private val lanes: Map<PuzzleMode, Lane> = mapOf(
        PuzzleMode.TACTIC to Lane(PuzzleMode.TACTIC, generatePuzzlesUseCase::generateForGame),
        PuzzleMode.MISTAKE to Lane(PuzzleMode.MISTAKE, generateMistakePuzzlesUseCase::generateForGame),
    )

    init {
        lanes.values.forEach { lane -> scope.launch { lane.run() } }
    }

    /** 모든 종류의 퍼즐 생성을 예약한다 */
    override fun schedule(gameId: Long) {
        lanes.values.forEach { it.offer(gameId) }
    }

    @EventListener(ApplicationReadyEvent::class)
    fun backfillOnStartup() {
        if (!backfillOnStartup) return
        lanes.values.forEach { lane ->
            scope.launch {
                try {
                    val pending = puzzleRepository.findGameIdsPendingGeneration(lane.mode)
                    if (pending.isNotEmpty()) log.info { "puzzle backfill scheduled: mode=${lane.mode} games=${pending.size}" }
                    pending.forEach(lane::offer)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.warn(e) { "puzzle backfill lookup failed: mode=${lane.mode}" }
                }
            }
        }
    }

    override fun destroy() {
        lanes.values.forEach { it.close() }
        scope.cancel()
    }

    /** 한 종류의 생성 큐 */
    private class Lane(val mode: PuzzleMode, private val generate: suspend (Long) -> Int) {
        private val queue = Channel<Long>(Channel.UNLIMITED)

        /** 큐에서 대기 중인 게임 — 같은 게임을 여러 번 넣지 않는다(처리 시작 시 빠지므로 처리 중 재예약은 다시 들어간다) */
        private val queued = ConcurrentHashMap.newKeySet<Long>()

        fun offer(gameId: Long) {
            if (queued.add(gameId)) queue.trySend(gameId)
        }

        suspend fun run() {
            for (gameId in queue) {
                queued.remove(gameId)
                try {
                    generate(gameId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.warn(e) { "puzzle generation failed: mode=$mode gameId=$gameId" }
                }
            }
        }

        fun close() {
            queue.close()
        }
    }
}
