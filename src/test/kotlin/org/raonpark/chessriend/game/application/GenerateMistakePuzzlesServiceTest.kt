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
import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis
import org.raonpark.chessriend.game.domain.analysis.EngineLine
import org.raonpark.chessriend.game.domain.analysis.GamePhase
import org.raonpark.chessriend.game.domain.analysis.MoveContext
import org.raonpark.chessriend.game.domain.analysis.PieceKind
import org.raonpark.chessriend.game.domain.puzzle.CandidateGrade
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.port.out.CandidateEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** 장면 단계 판정용 기물 배치 — 시작 배치(오프닝)와 나이트를 하나씩 교환한 배치(미들게임) */
private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
private const val MIDDLE = "r1bqkb1r/pppppppp/8/8/8/8/PPPPPPPP/R1BQKB1R w KQkq - 0 1"

class GenerateMistakePuzzlesServiceTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>()
    val analysisRepository = mockk<GameAnalysisRepository>()
    val puzzleRepository = mockk<PuzzleRepository>()
    val candidateEngine = mockk<CandidateEngine>()
    val chessRules = mockk<ChessRules>()

    val service = GenerateMistakePuzzlesService(
        gameRepository, analysisRepository, puzzleRepository, candidateEngine, chessRules,
    )

    // 백 = 나(me). 0:e4(나) 1:e5 2:Nf3(나) 3:Nc6 4:Bc4(나) 5:Nf6
    val sans = listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6")
    // fens[i] = i번째 수 직전. 4번째 수(Bc4) 직전부터 미들게임
    val fens = listOf("$START#0", "$START#1", "$START#2", "$START#3", "$MIDDLE#4", "$MIDDLE#5", "$MIDDLE#6")
    val ucis = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6")

    fun game(owner: String = "me") = Game(
        id = 1L,
        source = GameSource.LICHESS,
        sourceGameId = "src-1",
        ownerUsername = owner,
        players = Players(white = Player("me", 1500), black = Player("opp", 1500)),
        moves = sans.mapIndexed { i, san ->
            Move(i / 2 + 1, if (i % 2 == 0) Color.WHITE else Color.BLACK, san, "", null, null)
        },
        result = GameResult.WHITE_WIN,
        timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
        opening = null,
        pgn = "",
        playedAt = Instant.now(),
        importedAt = Instant.now(),
    )

    fun analysis(vararg classifications: String?) = GameAnalysisData(
        evaluations = classifications.mapIndexed { i, c -> MoveEvaluationData(i, EvalScore(cp = 0), EvalScore(cp = 0), 0, c) },
        depth = 18,
        analyzedAt = "2026-12-24T00:00:00Z",
    )

    fun line(move: String, cp: Int, pv: List<String> = listOf(move)) = EngineLine(move, EvalScore(cp = cp), pv)

    /** 정답 [best](+400) · 괜찮은 수 d2d4(+250) · 나쁜 수 a2a3(0) */
    fun candidates(best: String = "h2h3", pv: List<String> = listOf(best, "h7h6")) = CandidateAnalysis(
        lines = listOf(line(best, 400, pv), line("d2d4", 250), line("a2a3", 0)),
        depth = 30,
    )

    val saved = slot<List<Puzzle>>()

    beforeEach {
        clearAllMocks()
        saved.clear()
        coEvery { gameRepository.findById(1L) } returns game()
        every { chessRules.reconstructFens(sans) } returns fens
        sans.indices.forEach { i ->
            every { chessRules.analyzeMove(fens[i], sans[i]) } returns MoveContext(PieceKind.PAWN, null, false, uci = ucis[i])
        }
        coEvery { candidateEngine.analyze(any()) } returns candidates()
        coEvery { puzzleRepository.replaceForGame(1L, PuzzleMode.MISTAKE, capture(saved)) } returns Unit
    }

    describe("generateForGame") {
        it("게임이나 분석이 없으면 아무것도 하지 않는다") {
            coEvery { gameRepository.findById(2L) } returns null
            service.generateForGame(2L) shouldBe 0

            coEvery { analysisRepository.findByGameId(1L) } returns null
            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { puzzleRepository.replaceForGame(any(), any(), any()) }
        }

        it("소유자를 알 수 없으면 퍼즐 0개로 교체(완료 표시)하고 엔진은 부르지 않는다") {
            coEvery { gameRepository.findById(1L) } returns game(owner = "")
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, null, "blunder")

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
            coVerify(exactly = 0) { candidateEngine.analyze(any()) }
        }

        it("내 실수 직전 장면에서 엔진 최선수를 정답으로, 후보 판정·수순·단계를 담아 만든다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, null, "mistake")

            service.generateForGame(1L) shouldBe 1

            val puzzle = saved.captured.single()
            puzzle.mode shouldBe PuzzleMode.MISTAKE
            puzzle.moveIndex shouldBe 2
            puzzle.color shouldBe Color.WHITE
            puzzle.fen shouldBe fens[2]
            puzzle.lastMove shouldBe "e7e5"
            puzzle.lastMoveSan shouldBe "e5"
            puzzle.playedSan shouldBe "Nf3"
            puzzle.playedClassification shouldBe "mistake"
            puzzle.opponentClassification shouldBe null
            puzzle.solution shouldBe listOf("h2h3")
            puzzle.candidates.map { it.move to it.grade } shouldBe listOf(
                "h2h3" to CandidateGrade.BEST,
                "d2d4" to CandidateGrade.GOOD,
                "a2a3" to CandidateGrade.BAD,
            )
            puzzle.bestLine shouldBe listOf("h2h3", "h7h6")
            puzzle.phase shouldBe GamePhase.OPENING
            coVerify(exactly = 1) { candidateEngine.analyze(fens[2]) }
        }

        it("장면 단계는 게임 전체 기물 배치로 매긴다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, null, null, null, "blunder")

            service.generateForGame(1L)

            saved.captured.single().phase shouldBe GamePhase.MIDDLEGAME
        }

        it("상대 수, 부정확한 수, 분류 없는 수는 엔진에 묻지 않는다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "inaccuracy", "mistake", null, null)

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
            coVerify(exactly = 0) { candidateEngine.analyze(any()) }
        }

        it("첫 수는 직전 상대 수가 없어 내지 않는다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis("blunder")

            service.generateForGame(1L) shouldBe 0
            coVerify(exactly = 0) { candidateEngine.analyze(any()) }
        }

        it("깊게 보니 실전 수가 최선수였던 장면은 내지 않는다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, null, "mistake", null, "blunder")
            coEvery { candidateEngine.analyze(fens[2]) } returns candidates(best = "g1f3")

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().moveIndex shouldBe 4
        }

        it("1·2순위가 사실상 동률인 장면은 내지 않는다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, null, "mistake")
            coEvery { candidateEngine.analyze(fens[2]) } returns CandidateAnalysis(
                lines = listOf(line("h2h3", 100), line("d2d4", 90)),
                depth = 30,
            )

            service.generateForGame(1L) shouldBe 0
        }

        it("정답 수순은 최대 10수까지만 담는다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, null, "mistake")
            val longPv = listOf("h2h3") + (1..14).map { "m$it" }
            coEvery { candidateEngine.analyze(fens[2]) } returns candidates(pv = longPv)

            service.generateForGame(1L)

            saved.captured.single().bestLine shouldHaveSize 10
        }
    }
})
