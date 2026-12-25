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
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private val log = KotlinLogging.logger {}

/**
 * 퍼즐 생성 백그라운드 워커.
 *
 * - 분석이 저장되면 [schedule] 로 게임을 큐에 넣고 즉시 반환한다 → 분석 완료 응답이 늦어지지 않는다.
 * - 퍼즐 종류([PuzzleMode])마다 큐가 따로 있고, 각 큐는 **한 번에 한 게임씩** 처리한다.
 *   - 전술: 게임 분석과 같은 엔진 풀을 쓰되, 분석이 풀을 다 쓰고 있으면 기다린다([AnalysisActivity]).
 *   - 내 실수: 퍼즐 생성 전용 엔진으로 장면마다 몇 분씩 걸린다. 큐가 따로라 이게 밀려 있어도 전술 퍼즐은 기다리지 않는다.
 * - **할 일의 기준은 DB 다.** 큐는 크기가 정해진 버퍼일 뿐이고, 분석은 있는데 생성 표시가 없는 게임이 할 일이다.
 *   큐가 차서 못 넣은 게임이 있거나 서버가 막 떴으면, 큐를 비운 뒤 DB 에서 정해진 수만큼 다시 가져온다.
 * - 실패(엔진 오류 등)는 로그만 남긴다. 완료 표시가 없으니 다음 서버 시작 때 다시 시도된다.
 */
@Component
@EnableConfigurationProperties(PuzzleGenerationProperties::class)
class PuzzleGenerationWorker(
    generatePuzzlesUseCase: GeneratePuzzlesUseCase,
    generateMistakePuzzlesUseCase: GenerateMistakePuzzlesUseCase,
    private val puzzleRepository: PuzzleRepository,
    private val props: PuzzleGenerationProperties,
) : SchedulePuzzleGenerationUseCase, DisposableBean {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("puzzle-generation"))

    private val lanes: List<Lane> = listOf(
        Lane(PuzzleMode.TACTIC, generatePuzzlesUseCase::generateForGame),
        Lane(PuzzleMode.MISTAKE, generateMistakePuzzlesUseCase::generateForGame),
    )

    init {
        lanes.forEach { lane -> scope.launch { lane.run() } }
    }

    /** 모든 종류의 퍼즐 생성을 예약한다 */
    override fun schedule(gameId: Long) {
        lanes.forEach { it.offer(gameId) }
    }

    @EventListener(ApplicationReadyEvent::class)
    fun backfillOnStartup() {
        if (props.backfillOnStartup) lanes.forEach { it.requestRefill() }
    }

    override fun destroy() {
        scope.cancel()
    }

    /** 한 종류의 생성 큐 */
    private inner class Lane(private val mode: PuzzleMode, private val generate: suspend (Long) -> Int) {
        private val queue = Channel<Long>(props.queueCapacity)

        /** 큐에서 대기 중인 게임 — 같은 게임을 여러 번 넣지 않는다(처리 시작 시 빠지므로 처리 중 재예약은 다시 들어간다) */
        private val queued = ConcurrentHashMap.newKeySet<Long>()

        /** 이번 서버 실행에서 실패한 게임 — 완료 표시가 없어 DB 에서 계속 나오므로, 끝없이 되풀이하지 않게 뺀다 */
        private val failed = HashSet<Long>()

        /** DB 에 큐로 옮기지 못한 할 일이 남아 있을 수 있음 */
        private val refillNeeded = AtomicBoolean(false)

        /** 할 일이 생겼다는 신호. 처리 중에 온 신호도 하나는 남아 있어 놓치지 않는다 */
        private val wakeUp = Channel<Unit>(Channel.CONFLATED)

        fun offer(gameId: Long) {
            if (queued.add(gameId) && queue.trySend(gameId).isFailure) {
                queued.remove(gameId)
                refillNeeded.set(true)
                log.info { "puzzle queue is full, will be picked up from DB later: mode=$mode gameId=$gameId" }
            }
            wakeUp.trySend(Unit)
        }

        fun requestRefill() {
            refillNeeded.set(true)
            wakeUp.trySend(Unit)
        }

        suspend fun run() {
            for (signal in wakeUp) {
                do {
                    drainQueue()
                } while (refillNeeded.getAndSet(false) && refill())
            }
        }

        private suspend fun drainQueue() {
            while (true) {
                val gameId = queue.tryReceive().getOrNull() ?: return
                queued.remove(gameId)
                try {
                    generate(gameId)
                    failed.remove(gameId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed.add(gameId)
                    log.warn(e) { "puzzle generation failed: mode=$mode gameId=$gameId" }
                }
            }
        }

        /** DB 에서 다음 묶음을 큐로 옮긴다. 옮긴 게임이 없으면 false */
        private suspend fun refill(): Boolean {
            val pending = try {
                puzzleRepository.findGameIdsPendingGeneration(mode, limit = props.refillBatchSize, excluding = failed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn(e) { "puzzle backfill lookup failed: mode=$mode" }
                refillNeeded.set(true) // 다음 신호 때 다시 조회한다
                return false
            }
            if (pending.isEmpty()) return false

            log.info { "puzzle backfill scheduled: mode=$mode games=${pending.size}" }
            // 묶음이 꽉 찼으면 DB 에 더 남아 있을 수 있다
            if (pending.size == props.refillBatchSize) refillNeeded.set(true)
            pending.forEach(::offer)
            return true
        }
    }
}
