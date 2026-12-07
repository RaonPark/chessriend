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
 * - 큐는 **한 번에 한 게임씩** 처리한다 → 엔진 풀(기본 2개) 중 하나만 써서 다른 게임 분석을 막지 않는다.
 * - 서버가 뜨면(`chess.puzzle.backfill-on-startup`, 기본 true) 분석은 있지만 퍼즐 생성 표시가 없는 게임을 모두 예약한다.
 *   (이 기능 전에 분석된 게임 + 생성 중 서버가 꺼졌던 게임)
 * - 실패(엔진 오류 등)는 로그만 남긴다. 완료 표시가 없으니 다음 서버 시작 때 다시 시도된다.
 */
@Component
class PuzzleGenerationWorker(
    private val generatePuzzlesUseCase: GeneratePuzzlesUseCase,
    private val puzzleRepository: PuzzleRepository,
    @param:Value("\${chess.puzzle.backfill-on-startup:true}") private val backfillOnStartup: Boolean,
) : SchedulePuzzleGenerationUseCase, DisposableBean {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("puzzle-generation"))
    private val queue = Channel<Long>(Channel.UNLIMITED)
    /** 큐에서 대기 중인 게임 — 같은 게임을 여러 번 넣지 않는다(처리 시작 시 빠지므로 처리 중 재예약은 다시 들어간다) */
    private val queued = ConcurrentHashMap.newKeySet<Long>()

    init {
        scope.launch {
            for (gameId in queue) {
                queued.remove(gameId)
                generate(gameId)
            }
        }
    }

    override fun schedule(gameId: Long) {
        if (queued.add(gameId)) queue.trySend(gameId)
    }

    @EventListener(ApplicationReadyEvent::class)
    fun backfillOnStartup() {
        if (!backfillOnStartup) return
        scope.launch {
            try {
                val pending = puzzleRepository.findGameIdsPendingGeneration()
                if (pending.isNotEmpty()) log.info { "puzzle backfill scheduled: games=${pending.size}" }
                pending.forEach(::schedule)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn(e) { "puzzle backfill lookup failed" }
            }
        }
    }

    private suspend fun generate(gameId: Long) {
        try {
            generatePuzzlesUseCase.generateForGame(gameId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "puzzle generation failed: gameId=$gameId" }
        }
    }

    override fun destroy() {
        queue.close()
        scope.cancel()
    }
}
