package org.raonpark.chessriend.game.application

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.port.`in`.GenerateMistakePuzzlesUseCase
import org.raonpark.chessriend.game.port.`in`.GeneratePuzzlesUseCase
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.shared.exception.EngineUnavailableException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds

class PuzzleGenerationWorkerTest : DescribeSpec({

    fun mistakes(): GenerateMistakePuzzlesUseCase = mockk<GenerateMistakePuzzlesUseCase>().also {
        coEvery { it.generateForGame(any()) } returns 0
    }

    describe("schedule") {
        it("예약한 게임을 백그라운드에서 생성한다") {
            val generate = mockk<GeneratePuzzlesUseCase>()
            coEvery { generate.generateForGame(any()) } returns 1
            val worker = PuzzleGenerationWorker(generate, mistakes(), mockk(), NO_BACKFILL)

            worker.schedule(1L)
            worker.schedule(2L)

            coVerify(timeout = 2_000) { generate.generateForGame(1L) }
            coVerify(timeout = 2_000) { generate.generateForGame(2L) }
            worker.destroy()
        }

        it("전술 퍼즐과 내 실수 퍼즐을 모두 만든다") {
            val generate = mockk<GeneratePuzzlesUseCase>()
            coEvery { generate.generateForGame(any()) } returns 0
            val mistake = mistakes()
            val worker = PuzzleGenerationWorker(generate, mistake, mockk(), NO_BACKFILL)

            worker.schedule(1L)

            coVerify(timeout = 2_000) { generate.generateForGame(1L) }
            coVerify(timeout = 2_000) { mistake.generateForGame(1L) }
            worker.destroy()
        }

        it("내 실수 퍼즐 생성이 오래 걸려도 전술 퍼즐 생성은 기다리지 않는다") {
            val generate = mockk<GeneratePuzzlesUseCase>()
            coEvery { generate.generateForGame(any()) } returns 0
            val mistake = mockk<GenerateMistakePuzzlesUseCase>()
            val gate = CompletableDeferred<Unit>()
            coEvery { mistake.generateForGame(any()) } coAnswers { gate.await(); 0 }
            val worker = PuzzleGenerationWorker(generate, mistake, mockk(), NO_BACKFILL)

            worker.schedule(1L)
            worker.schedule(2L)

            coVerify(timeout = 2_000) { generate.generateForGame(2L) }
            gate.complete(Unit)
            worker.destroy()
        }

        it("한 게임이 실패해도 다음 게임은 계속 처리한다") {
            val generate = mockk<GeneratePuzzlesUseCase>()
            coEvery { generate.generateForGame(1L) } throws EngineUnavailableException("stockfish down")
            coEvery { generate.generateForGame(2L) } returns 0
            val worker = PuzzleGenerationWorker(generate, mistakes(), mockk(), NO_BACKFILL)

            worker.schedule(1L)
            worker.schedule(2L)

            coVerify(timeout = 2_000) { generate.generateForGame(2L) }
            worker.destroy()
        }

        it("대기 중인 게임을 다시 예약해도 한 번만 처리한다") {
            val generate = mockk<GeneratePuzzlesUseCase>()
            val gate = CompletableDeferred<Unit>()
            // 1번 게임 처리 중에 2번을 두 번 예약 → 큐에는 한 번만 들어간다
            coEvery { generate.generateForGame(1L) } coAnswers { gate.await(); 0 }
            coEvery { generate.generateForGame(2L) } returns 0
            val worker = PuzzleGenerationWorker(generate, mistakes(), mockk(), NO_BACKFILL)

            worker.schedule(1L)
            coVerify(timeout = 2_000) { generate.generateForGame(1L) }
            worker.schedule(2L)
            worker.schedule(2L)
            gate.complete(Unit)

            coVerify(timeout = 2_000, exactly = 1) { generate.generateForGame(2L) }
            worker.destroy()
        }
    }

    describe("backfillOnStartup") {
        it("켜져 있으면 종류마다 생성 표시가 없는 분석 게임을 그 종류로만 예약한다") {
            val generate = mockk<GeneratePuzzlesUseCase>()
            coEvery { generate.generateForGame(any()) } returns 0
            val mistake = mistakes()
            val repository = mockk<PuzzleRepository>()
            coEvery { repository.findGameIdsPendingGeneration(PuzzleMode.TACTIC, 20, any()) } returns listOf(10L)
            coEvery { repository.findGameIdsPendingGeneration(PuzzleMode.MISTAKE, 20, any()) } returns listOf(10L, 11L)
            val worker = PuzzleGenerationWorker(generate, mistake, repository, PuzzleGenerationProperties())

            worker.backfillOnStartup()

            coVerify(timeout = 2_000) { generate.generateForGame(10L) }
            coVerify(timeout = 2_000) { mistake.generateForGame(10L) }
            coVerify(timeout = 2_000) { mistake.generateForGame(11L) }
            coVerify(exactly = 0) { generate.generateForGame(11L) }
            worker.destroy()
        }

        it("꺼져 있으면 아무것도 하지 않는다") {
            val repository = mockk<PuzzleRepository>()
            val worker = PuzzleGenerationWorker(mockk(), mockk(), repository, NO_BACKFILL)

            worker.backfillOnStartup()

            coVerify(exactly = 0) { repository.findGameIdsPendingGeneration(any(), any(), any()) }
            worker.destroy()
        }

        it("DB 에서 정해진 수만큼씩 나눠 가져와 모두 처리하고, 다 끝나면 조회를 멈춘다") {
            val pending = PendingGames((1L..5L).toList())
            val worker = PuzzleGenerationWorker(
                pending.generator(), mistakes(), pending.repository, PuzzleGenerationProperties(refillBatchSize = 2),
            )

            worker.backfillOnStartup()

            eventually(2.seconds) { pending.generated shouldContainExactly listOf(1L, 2L, 3L, 4L, 5L) }
            // 2판 + 2판 + 1판(덜 찼으니 끝)
            coVerify(exactly = 3) { pending.repository.findGameIdsPendingGeneration(PuzzleMode.TACTIC, 2, any()) }
            worker.destroy()
        }

        it("계속 실패하는 게임은 다시 가져오지 않는다") {
            val pending = PendingGames(listOf(1L, 2L, 3L))
            val generate = pending.generator(failing = setOf(1L))
            val worker = PuzzleGenerationWorker(
                generate, mistakes(), pending.repository, PuzzleGenerationProperties(refillBatchSize = 1),
            )

            worker.backfillOnStartup()

            eventually(2.seconds) { pending.generated shouldContainExactly listOf(2L, 3L) }
            coVerify(exactly = 1) { generate.generateForGame(1L) }
            worker.destroy()
        }
    }

    describe("큐 상한") {
        it("큐가 차서 못 넣은 게임은 큐가 빈 뒤 DB 에서 가져와 빠짐없이 처리한다") {
            val pending = PendingGames(listOf(1L, 2L, 3L, 4L, 5L))
            val gate = CompletableDeferred<Unit>()
            val generate = pending.generator(before = { if (it == 1L) gate.await() })
            val worker = PuzzleGenerationWorker(
                generate, mistakes(), pending.repository,
                PuzzleGenerationProperties(backfillOnStartup = false, queueCapacity = 2, refillBatchSize = 10),
            )

            worker.schedule(1L)
            coVerify(timeout = 2_000) { generate.generateForGame(1L) }
            // 1번을 처리하는 동안 2·3번만 큐에 들어가고 4·5번은 넘친다
            (2L..5L).forEach(worker::schedule)
            gate.complete(Unit)

            eventually(2.seconds) { pending.generated shouldContainExactly listOf(1L, 2L, 3L, 4L, 5L) }
            coVerify(exactly = 1) { pending.repository.findGameIdsPendingGeneration(PuzzleMode.TACTIC, 10, any()) }
            worker.destroy()
        }

        it("넘친 게임이 없으면 DB 를 조회하지 않는다") {
            val pending = PendingGames(listOf(1L))
            val worker = PuzzleGenerationWorker(pending.generator(), mistakes(), pending.repository, NO_BACKFILL)

            worker.schedule(1L)

            eventually(2.seconds) { pending.generated shouldContainExactly listOf(1L) }
            coVerify(exactly = 0) { pending.repository.findGameIdsPendingGeneration(any(), any(), any()) }
            worker.destroy()
        }
    }
}) {
    /** 생성 표시가 없는 게임을 흉내 낸다 — 생성에 성공하면 목록에서 빠진다 */
    private class PendingGames(ids: List<Long>) {
        private val pending = CopyOnWriteArrayList(ids)
        val generated = CopyOnWriteArrayList<Long>()

        val repository = mockk<PuzzleRepository>().also {
            coEvery { it.findGameIdsPendingGeneration(PuzzleMode.MISTAKE, any(), any()) } returns emptyList()
            coEvery { it.findGameIdsPendingGeneration(PuzzleMode.TACTIC, any(), any()) } answers {
                val excluding = thirdArg<Set<Long>>()
                pending.filter { id -> id !in excluding }.take(secondArg())
            }
        }

        fun generator(
            failing: Set<Long> = emptySet(),
            before: suspend (Long) -> Unit = {},
        ): GeneratePuzzlesUseCase = mockk<GeneratePuzzlesUseCase>().also {
            coEvery { it.generateForGame(any()) } coAnswers {
                val id = firstArg<Long>()
                before(id)
                if (id in failing) throw EngineUnavailableException("stockfish down")
                pending.remove(id)
                generated += id
                1
            }
        }
    }

    private companion object {
        val NO_BACKFILL = PuzzleGenerationProperties(backfillOnStartup = false)
    }
}
