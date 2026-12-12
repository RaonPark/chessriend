package org.raonpark.chessriend.game.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.test.runTest
import org.raonpark.chessriend.game.adapter.out.engine.ChessEngineProperties
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.domain.analysis.AnalysisProgress
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.port.`in`.SchedulePuzzleGenerationUseCase
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.exception.GameNotFoundException
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RunGameAnalysisServiceTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>()
    val chessEngine = mockk<ChessEngine>()
    val chessRules = mockk<ChessRules>()
    val analysisRepository = mockk<GameAnalysisRepository>()
    val props = ChessEngineProperties(depth = 18)

    val puzzleScheduler = mockk<SchedulePuzzleGenerationUseCase>(relaxed = true)

    val service = RunGameAnalysisService(gameRepository, chessEngine, chessRules, analysisRepository, props, puzzleScheduler)

    fun game(id: Long) = Game(
        id = id,
        source = GameSource.LICHESS,
        sourceGameId = "src-$id",
        ownerUsername = "u",
        players = Players(Player("W", 1500), Player("B", 1500)),
        moves = listOf(
            Move(1, Color.WHITE, "e4", "", null, null),
            Move(1, Color.BLACK, "e5", "", null, null),
        ),
        result = GameResult.DRAW,
        timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
        opening = null,
        pgn = "1. e4 e5 1/2-1/2",
        playedAt = Instant.now(),
        importedAt = Instant.now(),
    )

    describe("runAnalysis") {
        it("게임이 없으면 GameNotFoundException") {
            coEvery { gameRepository.findById(999L) } returns null

            shouldThrow<GameNotFoundException> {
                service.runAnalysis(999L).toList()
            }
        }

        it("포지션별 진행률을 emit 하고 분석을 저장한 뒤 완료를 emit") {
            val fens = listOf("fen0", "fen1", "fen2")
            coEvery { gameRepository.findById(1L) } returns game(1L)
            every { chessRules.reconstructFens(listOf("e4", "e5")) } returns fens
            coEvery { chessEngine.evaluate("fen0", 18) } returns PositionEval(EvalScore(20, null))
            coEvery { chessEngine.evaluate("fen1", 18) } returns PositionEval(EvalScore(15, null))
            coEvery { chessEngine.evaluate("fen2", 18) } returns PositionEval(EvalScore(25, null))
            every { chessRules.analyzeMove(any(), any()) } returns null
            coEvery { analysisRepository.save(eq(1L), any()) } answers { secondArg() }

            val events = service.runAnalysis(1L).toList()

            // 3 progress + 1 complete
            events.size shouldBe 4
            (events[0] as AnalysisProgress.Progress) shouldBe AnalysisProgress.Progress(1, 3)
            (events[1] as AnalysisProgress.Progress) shouldBe AnalysisProgress.Progress(2, 3)
            (events[2] as AnalysisProgress.Progress) shouldBe AnalysisProgress.Progress(3, 3)

            val completed = events[3].shouldBeInstanceOf<AnalysisProgress.Completed>()
            completed.analysis.depth shouldBe 18
            completed.analysis.evaluations.size shouldBe 2 // 수 2개

            coVerify(exactly = 1) { analysisRepository.save(eq(1L), any()) }
            // 저장 후 퍼즐 생성은 백그라운드로 예약만 한다
            verify(exactly = 1) { puzzleScheduler.schedule(1L) }
        }

        it("동일 게임에 대한 동시 분석 요청은 Single-flight 로 합쳐져 엔진을 한 번만 돌린다") {
            clearMocks(gameRepository, chessEngine, chessRules, analysisRepository, puzzleScheduler)
            val gate = CompletableDeferred<Unit>()
            val entered = CompletableDeferred<Unit>()
            val fens = listOf("fen0", "fen1")

            coEvery { gameRepository.findById(2L) } returns game(2L)
            every { chessRules.reconstructFens(listOf("e4", "e5")) } returns fens
            coEvery { chessEngine.evaluate("fen0", 18) } coAnswers {
                entered.complete(Unit)
                gate.await()
                PositionEval(EvalScore(20, null))
            }
            coEvery { chessEngine.evaluate("fen1", 18) } returns PositionEval(EvalScore(10, null))
            every { chessRules.analyzeMove(any(), any()) } returns null
            coEvery { analysisRepository.save(eq(2L), any()) } answers { secondArg() }

            val (firstEvents, secondEvents) = coroutineScope {
                val first = async { service.runAnalysis(2L).toList() }
                entered.await()
                val second = async { service.runAnalysis(2L).toList() }
                gate.complete(Unit)
                first.await() to second.await()
            }

            firstEvents.last().shouldBeInstanceOf<AnalysisProgress.Completed>()
            secondEvents.last().shouldBeInstanceOf<AnalysisProgress.Completed>()
            coVerify(exactly = 1) { chessEngine.evaluate("fen0", 18) }
            coVerify(exactly = 1) { chessEngine.evaluate("fen1", 18) }
            coVerify(exactly = 1) { analysisRepository.save(eq(2L), any()) }
        }

        it("진행 중이던 분석이 취소돼도(서버 종료) 그 분석을 기다리던 요청은 멈춰 있지 않고 끝난다") {
            clearMocks(gameRepository, chessEngine, chessRules, analysisRepository, puzzleScheduler)
            val entered = CompletableDeferred<Unit>()
            coEvery { gameRepository.findById(3L) } returns game(3L)
            every { chessRules.reconstructFens(listOf("e4", "e5")) } returns listOf("fen0", "fen1")
            coEvery { chessEngine.evaluate("fen0", 18) } coAnswers {
                entered.complete(Unit)
                awaitCancellation()
            }
            // destroy() 가 스코프를 닫으므로 공유 service 대신 따로 만든다
            val local = RunGameAnalysisService(gameRepository, chessEngine, chessRules, analysisRepository, props, puzzleScheduler)

            val events = coroutineScope {
                val collecting = async { local.runAnalysis(3L).toList() }
                entered.await()
                local.destroy()
                withTimeoutOrNull(2.seconds) { collecting.await() }
                    ?: run { collecting.cancel(); null }
            }

            events.shouldNotBeNull()
            events.none { it is AnalysisProgress.Completed } shouldBe true
        }
    }
})
