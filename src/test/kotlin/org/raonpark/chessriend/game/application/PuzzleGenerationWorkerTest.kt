package org.raonpark.chessriend.game.application

import io.kotest.core.spec.style.DescribeSpec
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.port.`in`.GenerateMistakePuzzlesUseCase
import org.raonpark.chessriend.game.port.`in`.GeneratePuzzlesUseCase
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.shared.exception.EngineUnavailableException

class PuzzleGenerationWorkerTest : DescribeSpec({

    fun mistakes(): GenerateMistakePuzzlesUseCase = mockk<GenerateMistakePuzzlesUseCase>().also {
        coEvery { it.generateForGame(any()) } returns 0
    }

    describe("schedule") {
        it("예약한 게임을 백그라운드에서 생성한다") {
            val generate = mockk<GeneratePuzzlesUseCase>()
            coEvery { generate.generateForGame(any()) } returns 1
            val worker = PuzzleGenerationWorker(generate, mistakes(), mockk(), backfillOnStartup = false)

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
            val worker = PuzzleGenerationWorker(generate, mistake, mockk(), backfillOnStartup = false)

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
            val worker = PuzzleGenerationWorker(generate, mistake, mockk(), backfillOnStartup = false)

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
            val worker = PuzzleGenerationWorker(generate, mistakes(), mockk(), backfillOnStartup = false)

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
            val worker = PuzzleGenerationWorker(generate, mistakes(), mockk(), backfillOnStartup = false)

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
            coEvery { repository.findGameIdsPendingGeneration(PuzzleMode.TACTIC) } returns listOf(10L)
            coEvery { repository.findGameIdsPendingGeneration(PuzzleMode.MISTAKE) } returns listOf(10L, 11L)
            val worker = PuzzleGenerationWorker(generate, mistake, repository, backfillOnStartup = true)

            worker.backfillOnStartup()

            coVerify(timeout = 2_000) { generate.generateForGame(10L) }
            coVerify(timeout = 2_000) { mistake.generateForGame(10L) }
            coVerify(timeout = 2_000) { mistake.generateForGame(11L) }
            coVerify(exactly = 0) { generate.generateForGame(11L) }
            worker.destroy()
        }

        it("꺼져 있으면 아무것도 하지 않는다") {
            val repository = mockk<PuzzleRepository>()
            val worker = PuzzleGenerationWorker(mockk(), mockk(), repository, backfillOnStartup = false)

            worker.backfillOnStartup()

            coVerify(exactly = 0) { repository.findGameIdsPendingGeneration(any()) }
            worker.destroy()
        }
    }
})
