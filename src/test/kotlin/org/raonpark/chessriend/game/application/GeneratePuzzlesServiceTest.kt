package org.raonpark.chessriend.game.application

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.GameResult
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.Move
import org.raonpark.chessriend.game.domain.MoveEvaluationData
import org.raonpark.chessriend.game.domain.Player
import org.raonpark.chessriend.game.domain.Players
import org.raonpark.chessriend.game.domain.TimeCategory
import org.raonpark.chessriend.game.domain.TimeControl
import org.raonpark.chessriend.game.domain.analysis.MoveContext
import org.raonpark.chessriend.game.domain.analysis.PieceKind
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.game.port.out.PuzzleThemeTagger
import org.raonpark.chessriend.game.port.out.ZugzwangProbe
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class GeneratePuzzlesServiceTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>()
    val analysisRepository = mockk<GameAnalysisRepository>()
    val puzzleRepository = mockk<PuzzleRepository>()
    val chessEngine = mockk<ChessEngine>()
    val chessRules = mockk<ChessRules>()
    val themeTagger = mockk<PuzzleThemeTagger>()

    val service = GeneratePuzzlesService(
        gameRepository, analysisRepository, puzzleRepository, chessEngine, chessRules, themeTagger,
    )

    // 백 = 나(me), 흑 = 상대. 0:e4(나) 1:f6(상대) 2:d4(나) 3:g5(상대)
    val sans = listOf("e4", "f6", "d4", "g5")
    val fens = listOf("f0", "f1", "f2", "f3", "f4")

    fun game(owner: String = "me", moves: List<String> = sans) = Game(
        id = 1L,
        source = GameSource.LICHESS,
        sourceGameId = "src-1",
        ownerUsername = owner,
        players = Players(white = Player("me", 1500), black = Player("opp", 1500)),
        moves = moves.mapIndexed { i, san ->
            Move(i / 2 + 1, if (i % 2 == 0) Color.WHITE else Color.BLACK, san, "", null, null)
        },
        result = GameResult.WHITE_WIN,
        timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
        opening = null,
        pgn = "",
        playedAt = Instant.now(),
        importedAt = Instant.now(),
    )

    fun evaluation(index: Int, classification: String?) =
        MoveEvaluationData(index, EvalScore(0, null), EvalScore(0, null), 0, classification)

    fun analysis(vararg classifications: String?) = GameAnalysisData(
        evaluations = classifications.mapIndexed { i, c -> evaluation(i, c) },
        depth = 18,
        analyzedAt = "2026-12-07T00:00:00Z",
    )

    fun cp(v: Int) = EvalScore(cp = v, mate = null)
    fun eval(best: EvalScore, second: EvalScore?, bestMove: String?) = PositionEval(best, second, bestMove)

    val saved = slot<List<Puzzle>>()

    beforeEach {
        clearAllMocks()
        saved.clear()
        coEvery { gameRepository.findById(1L) } returns game()
        every { chessRules.reconstructFens(any()) } returns fens
        every { chessRules.analyzeMove("f1", "f6") } returns MoveContext(PieceKind.PAWN, null, false, uci = "f7f6")
        every { chessRules.analyzeMove("f3", "g5") } returns MoveContext(PieceKind.PAWN, null, false, uci = "g7g5")
        every { chessRules.isGameOver(any()) } returns false
        coEvery { puzzleRepository.replaceForGame(1L, capture(saved)) } returns Unit
        every { themeTagger.tag(any(), any(), any()) } returns emptySet()
        every { themeTagger.zugzwangProbes(any(), any()) } returns emptyList()
    }

    describe("generateForGame") {
        it("게임이나 분석이 없으면 아무것도 하지 않는다") {
            coEvery { gameRepository.findById(2L) } returns null
            service.generateForGame(2L) shouldBe 0

            coEvery { analysisRepository.findByGameId(1L) } returns null
            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { puzzleRepository.replaceForGame(any(), any()) }
        }

        it("소유자를 알 수 없으면 퍼즐 0개로 교체(완료 표시)하고 엔진은 부르지 않는다") {
            coEvery { gameRepository.findById(1L) } returns game(owner = "")
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }

        it("내 실수만 있고 상대 실수가 없으면 전술 퍼즐이 아니다 (예: 1수 메이트를 허용한 블런더)") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis("blunder", null, "mistake", null)

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }

        it("상대 블런더 직후 내가 유리해지는 유일수가 있으면 퍼즐 — 다음 내 차례가 유일수가 아니면 1수로 끝난다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "mistake", null)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(300), cp(0), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "p1"
            coEvery { chessEngine.evaluate("p1", 18) } returns eval(cp(300), cp(250), "g7g6")
            every { chessRules.applyUci("p1", "g7g6") } returns "p2"
            // 이미 크게 이기는 중이라 여러 수가 우세 유지 → 직전 내 수에서 종료
            coEvery { chessEngine.evaluate("p2", 18) } returns eval(cp(800), cp(600), "h5e5")

            service.generateForGame(1L) shouldBe 1

            val puzzle = saved.captured.single()
            puzzle.moveIndex shouldBe 2
            puzzle.color shouldBe Color.WHITE
            puzzle.fen shouldBe "f2"
            puzzle.lastMove shouldBe "f7f6"
            puzzle.lastMoveSan shouldBe "f6"
            puzzle.opponentClassification shouldBe "blunder"
            puzzle.solution shouldBe listOf("d1h5")
            puzzle.playedSan shouldBe "d4"
            puzzle.foundInGame shouldBe false
        }

        it("내 차례마다 유일수면 이어가되 내 수 3개에서 멈춘다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "mistake", null, null)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(300), cp(0), "m1")
            every { chessRules.applyUci("f2", "m1") } returns "a1"
            coEvery { chessEngine.evaluate("a1", 18) } returns eval(cp(300), cp(250), "r1")
            every { chessRules.applyUci("a1", "r1") } returns "b1"
            coEvery { chessEngine.evaluate("b1", 18) } returns eval(cp(400), cp(0), "m2")
            every { chessRules.applyUci("b1", "m2") } returns "a2"
            coEvery { chessEngine.evaluate("a2", 18) } returns eval(cp(400), cp(350), "r2")
            every { chessRules.applyUci("a2", "r2") } returns "b2"
            coEvery { chessEngine.evaluate("b2", 18) } returns eval(cp(500), cp(0), "m3")
            every { chessRules.applyUci("b2", "m3") } returns "a3"

            service.generateForGame(1L) shouldBe 1

            val puzzle = saved.captured.single()
            puzzle.solution shouldBe listOf("m1", "r1", "m2", "r2", "m3")
            // 실전 수(d4)가 실수 계열이 아니면 실전에서 찾은 것
            puzzle.foundInGame shouldBe true
            // 내 수 3개를 채우면 더 평가하지 않는다
            coVerify(exactly = 0) { chessEngine.evaluate("a3", any()) }
        }

        it("내 수 뒤 게임이 끝나면(메이트) 거기서 퍼즐이 끝난다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "blunder", null)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(EvalScore(null, 1), EvalScore(null, 1), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "mated"
            every { chessRules.isGameOver("mated") } returns true

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().solution shouldBe listOf("d1h5")
            saved.captured.single().foundInGame shouldBe false
        }

        it("첫 수가 유일수가 아니거나 유리하지 않으면 퍼즐이 아니다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, "mistake")
            // 1: 첫 수가 유일수가 아님 (75.1 vs 59.1)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(300), cp(100), "d1h5")

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("상대 실수로 게임이 끝나 내 수가 없으면 건너뛴다") {
            coEvery { gameRepository.findById(1L) } returns game(moves = listOf("e4", "f6"))
            every { chessRules.reconstructFens(any()) } returns listOf("f0", "f1", "f2")
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder")

            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }

        it("상대 실수가 여러 번이면 각각 퍼즐로 만든다") {
            coEvery { gameRepository.findById(1L) } returns game(moves = listOf("e4", "f6", "d4", "g5", "Qh5"))
            every { chessRules.reconstructFens(any()) } returns listOf("f0", "f1", "f2", "f3", "f4", "f5")
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "mistake", "mistake", null)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(300), cp(0), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "p1"
            coEvery { chessEngine.evaluate("f4", 18) } returns eval(cp(500), cp(0), "d1h5")
            every { chessRules.applyUci("f4", "d1h5") } returns "q1"
            // 상대 최선 응수를 모르면 내 수 하나로 끝
            coEvery { chessEngine.evaluate(match { it == "p1" || it == "q1" }, 18) } returns eval(cp(300), cp(0), null)

            service.generateForGame(1L) shouldBe 2

            saved.captured.map { it.moveIndex } shouldBe listOf(2, 4)
            saved.captured.map { it.foundInGame } shouldBe listOf(false, true)
            saved.captured.map { it.lastMoveSan } shouldBe listOf("f6", "g5")
        }
    }

    describe("테마") {
        // 상대 블런더(1: f6) 직후 1수 퍼즐 d1h5
        fun oneMovePuzzle() {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "mistake", null)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(300), cp(0), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "p1"
            coEvery { chessEngine.evaluate("p1", 18) } returns eval(cp(300), cp(0), null)
        }

        it("상대 실수 직전 포지션·상대 실수·정답 라인으로 판정한 테마를 저장한다") {
            oneMovePuzzle()
            every { themeTagger.tag("f1", "f7f6", listOf("d1h5")) } returns
                setOf(PuzzleTheme.FORK, PuzzleTheme.HANGING_PIECE)

            service.generateForGame(1L)

            saved.captured.single().themes shouldBe setOf(PuzzleTheme.FORK, PuzzleTheme.HANGING_PIECE)
        }

        it("상대가 차례를 넘길 수 있다면 크게 나아지는 후보가 있으면 ZUGZWANG") {
            oneMovePuzzle()
            every { themeTagger.zugzwangProbes("f2", listOf("d1h5")) } returns listOf(ZugzwangProbe("z", "zPass"))
            // 상대(흑): 둬야 하면 +5 로 백 승리(흑 13.7%) / 넘기면 0(흑 50%) → 36%p 차이
            coEvery { chessEngine.evaluate("z", 18) } returns eval(cp(500), cp(400), "e8d7")
            coEvery { chessEngine.evaluate("zPass", 18) } returns eval(cp(0), cp(0), "d5d6")

            service.generateForGame(1L)

            saved.captured.single().themes shouldBe setOf(PuzzleTheme.ZUGZWANG)
        }

        it("차례를 넘겨도 별 차이가 없으면 추크츠방이 아니다") {
            oneMovePuzzle()
            every { themeTagger.zugzwangProbes("f2", listOf("d1h5")) } returns listOf(ZugzwangProbe("z", "zPass"))
            coEvery { chessEngine.evaluate("z", 18) } returns eval(cp(500), cp(400), "e8d7")
            coEvery { chessEngine.evaluate("zPass", 18) } returns eval(cp(450), cp(400), "d5d6")

            service.generateForGame(1L)

            saved.captured.single().themes.shouldBeEmpty()
        }
    }
})
