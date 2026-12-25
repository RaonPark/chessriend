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
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.game.port.out.PuzzleThemeTagger
import org.raonpark.chessriend.game.port.out.ZugzwangProbe
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.raonpark.chessriend.game.adapter.out.engine.ChessEngineProperties
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class GeneratePuzzlesServiceTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>()
    val analysisRepository = mockk<GameAnalysisRepository>()
    val puzzleRepository = mockk<PuzzleRepository>()
    val chessEngine = mockk<ChessEngine>()
    val chessRules = mockk<ChessRules>()
    val themeTagger = mockk<PuzzleThemeTagger>()

    val analysisActivity = AnalysisActivity(ChessEngineProperties(poolSize = 1))

    val service = GeneratePuzzlesService(
        gameRepository, analysisRepository, puzzleRepository, chessEngine, chessRules, themeTagger, analysisActivity,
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

    fun cp(v: Int) = EvalScore(cp = v, mate = null)
    fun mate(n: Int) = EvalScore(cp = null, mate = n)
    fun eval(best: EvalScore, second: EvalScore?, bestMove: String?) = PositionEval(best, second, bestMove)

    /**
     * 실수 계열 수는 둔 쪽이 0 → −4.5 로 떨어진 것으로 둔다(백 관점 평가).
     * 상대(흑) 실수면 내 승률이 50 → 83.9% 로 33.9%p 올라 리체스 시작 조건(+30%p 초과, +4 이상)을 채운다.
     */
    fun evaluation(index: Int, classification: String?): MoveEvaluationData {
        val swing = if (classification in setOf("mistake", "blunder")) 450 else 0
        val after = if (index % 2 == 1) swing else -swing
        return MoveEvaluationData(index, cp(0), cp(after), swing, classification)
    }

    fun analysis(vararg classifications: String?) = GameAnalysisData(
        evaluations = classifications.mapIndexed { i, c -> evaluation(i, c) },
        depth = 18,
        analyzedAt = "2026-12-07T00:00:00Z",
    )

    /** 상대(흑)의 1: f6 만 [classification] 이고, 그 수 직전·직후 평가(백 관점)가 [before]·[after] 인 분석 */
    fun opportunity(before: EvalScore, after: EvalScore, classification: String = "blunder") = GameAnalysisData(
        evaluations = listOf(
            MoveEvaluationData(0, cp(0), before, 0, null),
            MoveEvaluationData(1, before, after, 0, classification),
            MoveEvaluationData(2, after, after, 0, null),
            MoveEvaluationData(3, after, after, 0, null),
        ),
        depth = 18,
        analyzedAt = "2026-12-07T00:00:00Z",
    )

    val saved = slot<List<Puzzle>>()

    /**
     * [start] 에서 내 수 2개짜리 우세 퍼즐: [first] → r1 → m2. 내 차례는 유일수(+5 = 86.3% vs 0 = 50.0%),
     * 상대 응수 뒤에도 +5 를 유지하고, 세 번째 내 차례는 여러 수가 좋아(+8 vs +6) m2 에서 끝난다.
     */
    fun twoMoveLine(start: String, first: String = "m1") {
        coEvery { chessEngine.evaluate(start, 18) } returns eval(cp(500), cp(0), first)
        every { chessRules.applyUci(start, first) } returns "$start-a1"
        coEvery { chessEngine.evaluate("$start-a1", 18) } returns eval(cp(500), cp(450), "r1")
        every { chessRules.applyUci("$start-a1", "r1") } returns "$start-b1"
        coEvery { chessEngine.evaluate("$start-b1", 18) } returns eval(cp(500), cp(0), "m2")
        every { chessRules.applyUci("$start-b1", "m2") } returns "$start-a2"
        coEvery { chessEngine.evaluate("$start-a2", 18) } returns eval(cp(500), cp(450), "r2")
        every { chessRules.applyUci("$start-a2", "r2") } returns "$start-b2"
        coEvery { chessEngine.evaluate("$start-b2", 18) } returns eval(cp(800), cp(600), "m3")
    }

    beforeEach {
        clearAllMocks()
        saved.clear()
        coEvery { gameRepository.findById(1L) } returns game()
        every { chessRules.reconstructFens(any()) } returns fens
        every { chessRules.analyzeMove("f1", "f6") } returns MoveContext(PieceKind.PAWN, null, false, uci = "f7f6")
        every { chessRules.analyzeMove("f3", "g5") } returns MoveContext(PieceKind.PAWN, null, false, uci = "g7g5")
        every { chessRules.isGameOver(any()) } returns false
        every { chessRules.hasMaximumCastlingRights(any()) } returns true
        every { chessRules.materialDiff(any(), any()) } returns 0
        coEvery { puzzleRepository.replaceForGame(1L, PuzzleMode.TACTIC, capture(saved)) } returns Unit
        every { themeTagger.tag(any(), any(), any()) } returns emptySet()
        every { themeTagger.zugzwangProbes(any(), any()) } returns emptyList()
    }

    describe("generateForGame") {
        it("게임이나 분석이 없으면 아무것도 하지 않는다") {
            coEvery { gameRepository.findById(2L) } returns null
            service.generateForGame(2L) shouldBe 0

            coEvery { analysisRepository.findByGameId(1L) } returns null
            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { puzzleRepository.replaceForGame(any(), any(), any()) }
        }

        it("게임 분석이 엔진 풀을 다 쓰고 있으면 끝날 때까지 엔진을 부르지 않는다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = cp(500))
            twoMoveLine("f2")
            analysisActivity.started()

            coroutineScope {
                val generating = async { service.generateForGame(1L) }
                delay(100)
                coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }

                analysisActivity.finished()
                withTimeout(2.seconds) { generating.await() }
            }
            coVerify(atLeast = 1) { chessEngine.evaluate(any(), any()) }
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

        it("상대 블런더 직후 유일수가 이어지다 여러 수가 좋아지면 직전 내 수에서 끝난다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "mistake", null)
            twoMoveLine("f2", first = "d1h5")

            service.generateForGame(1L) shouldBe 1

            val puzzle = saved.captured.single()
            puzzle.moveIndex shouldBe 2
            puzzle.color shouldBe Color.WHITE
            puzzle.fen shouldBe "f2"
            puzzle.lastMove shouldBe "f7f6"
            puzzle.lastMoveSan shouldBe "f6"
            puzzle.opponentClassification shouldBe "blunder"
            puzzle.solution shouldBe listOf("d1h5", "r1", "m2")
            puzzle.playedSan shouldBe "d4"
            puzzle.foundInGame shouldBe false
        }

        it("실전에서 둔 내 수가 실수 계열이 아니면 찾은 것으로 표시한다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "mistake", null, null)
            twoMoveLine("f2")

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().foundInGame shouldBe true
        }

        it("첫 수가 유일수가 아니면 퍼즐이 아니다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, "mistake")
            // 75.1 vs 59.1 → 16%p
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(300), cp(100), "d1h5")

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("합법 수가 하나뿐인 장면은 퍼즐이 아니다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(500), null, "d1h5")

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
            twoMoveLine("f2")
            twoMoveLine("f4")

            service.generateForGame(1L) shouldBe 2

            saved.captured.map { it.moveIndex } shouldBe listOf(2, 4)
            saved.captured.map { it.foundInGame } shouldBe listOf(false, true)
            saved.captured.map { it.lastMoveSan } shouldBe listOf("f6", "g5")
        }
    }

    describe("시작 조건") {
        it("첫 수의 1·2순위 승률 차가 35%p를 넘지 않으면 퍼즐이 아니다 (vs trikss: Rxg5 +2.43 vs Qh2 0.00, 21%p)") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(243), cp(0), "h5g5")
            every { chessRules.applyUci("f2", "h5g5") } returns "p1"
            coEvery { chessEngine.evaluate("p1", 18) } returns eval(cp(396), cp(466), "f5f6")
            every { chessRules.applyUci("p1", "f5f6") } returns "p2"
            coEvery { chessEngine.evaluate("p2", 18) } returns eval(cp(291), cp(74), "d3e4")

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("상대 수로 내 승률이 30%p 넘게 오르지 않았으면 엔진을 부르지 않는다") {
            // +2.0(67.6%) → +4.5(83.9%) = 16.3%p
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(200), after = cp(450))

            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }

        it("이미 기물로 앞서 있으면 엔진을 부르지 않는다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            every { chessRules.materialDiff("f2", Color.WHITE) } returns 1

            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }

        it("+4 미만이면 기물로 뒤진 장면에서만 퍼즐이 된다 (vs trikss: −2.23 → +3.88, 기물 −3)") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(-223), after = cp(388))
            twoMoveLine("f2")

            every { chessRules.materialDiff("f2", Color.WHITE) } returns 0
            service.generateForGame(1L) shouldBe 0
            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }

            every { chessRules.materialDiff("f2", Color.WHITE) } returns -3
            service.generateForGame(1L) shouldBe 1
        }

        it("킹과 룩이 제자리인데 캐슬링 권한이 없는 장면은 건너뛴다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            every { chessRules.hasMaximumCastlingRights("f2") } returns false

            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }

        it("게임에서 이미 나온 장면이 되풀이된 자리는 건너뛴다") {
            // 1: f6 직후 장면(2번)이 1번 장면과 같다
            every { chessRules.reconstructFens(any()) } returns listOf("f0", "x", "x", "f3", "f4")
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)

            service.generateForGame(1L) shouldBe 0

            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }
    }

    describe("우세 퍼즐") {
        it("유일수가 이어지면 내 수 3개를 넘어서도 이어간다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            // 내 차례 m1..m4 모두 유일수(86.3 vs 50.0), 상대 응수 뒤에도 +5 유지
            listOf("f2" to "m1", "b1" to "m2", "b2" to "m3", "b3" to "m4").forEachIndexed { i, (fen, move) ->
                coEvery { chessEngine.evaluate(fen, 18) } returns eval(cp(500), cp(0), move)
                every { chessRules.applyUci(fen, move) } returns "a${i + 1}"
                coEvery { chessEngine.evaluate("a${i + 1}", 18) } returns eval(cp(500), cp(450), "r${i + 1}")
                every { chessRules.applyUci("a${i + 1}", "r${i + 1}") } returns "b${i + 1}"
            }
            // 다섯 번째 내 차례는 여러 수가 좋다 → m4 에서 끝
            coEvery { chessEngine.evaluate("b4", 18) } returns eval(cp(800), cp(600), "m5")

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().solution shouldBe listOf("m1", "r1", "m2", "r2", "m3", "r3", "m4")
        }

        it("메이트가 아닌 1수짜리 우세 퍼즐은 버린다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            // 86.3% vs 50.0% → 36.3%p 유일수
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(500), cp(0), "m1")
            every { chessRules.applyUci("f2", "m1") } returns "a1"
            coEvery { chessEngine.evaluate("a1", 18) } returns eval(cp(500), cp(450), "r1")
            every { chessRules.applyUci("a1", "r1") } returns "b1"
            // 다음 내 차례는 여러 수가 좋다 → 내 수 1개로 끝나므로 버린다
            coEvery { chessEngine.evaluate("b1", 18) } returns eval(cp(800), cp(600), "m2")

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("도중에 내 우세가 +2 아래로 떨어지면 퍼즐을 버린다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            twoMoveLine("f2")
            // 상대 최선 응수 뒤 +1.5 → 퍼즐 폐기
            coEvery { chessEngine.evaluate("f2-a1", 18) } returns eval(cp(150), cp(100), "r1")

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("마지막 내 수가 강제 수(합법 수 하나)면 잘라낸다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            twoMoveLine("f2")
            // 세 번째 내 차례가 강제 수 m3 → 상대 r3 → 네 번째 내 차례는 여러 수가 좋다
            coEvery { chessEngine.evaluate("f2-b2", 18) } returns eval(cp(500), null, "m3")
            every { chessRules.applyUci("f2-b2", "m3") } returns "f2-a3"
            coEvery { chessEngine.evaluate("f2-a3", 18) } returns eval(cp(500), cp(450), "r3")
            every { chessRules.applyUci("f2-a3", "r3") } returns "f2-b3"
            coEvery { chessEngine.evaluate("f2-b3", 18) } returns eval(cp(800), cp(600), "m4")

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().solution shouldBe listOf("m1", "r1", "m2")
        }

        it("정답 수순이 게임에서 이미 나온 장면으로 돌아가면 퍼즐을 버린다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            twoMoveLine("f2")
            // 상대 응수 r1 뒤 장면이 게임 시작 장면과 같다
            every { chessRules.applyUci("f2-a1", "r1") } returns "f0"

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("내 수로 메이트가 되면 거기서 끝난다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", null, null)
            twoMoveLine("f2")
            every { chessRules.isGameOver("f2-a2") } returns true

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().solution shouldBe listOf("m1", "r1", "m2")
            coVerify(exactly = 0) { chessEngine.evaluate("f2-a2", any()) }
        }
    }

    describe("메이트 퍼즐") {
        it("15수 안 메이트가 보이면 메이트까지 이어간다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = mate(2))
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(mate(2), cp(0), "m1")
            every { chessRules.applyUci("f2", "m1") } returns "a1"
            coEvery { chessEngine.evaluate("a1", 18) } returns eval(mate(1), mate(1), "r1")
            every { chessRules.applyUci("a1", "r1") } returns "b1"
            coEvery { chessEngine.evaluate("b1", 18) } returns eval(mate(1), cp(0), "m2")
            every { chessRules.applyUci("b1", "m2") } returns "mated"
            every { chessRules.isGameOver("mated") } returns true

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().solution shouldBe listOf("m1", "r1", "m2")
        }

        it("1수 메이트는 메이트가 아닌 수가 모두 나쁘면(80% 이하) 퍼즐이 된다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = mate(1))
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(mate(1), cp(300), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "mated"
            every { chessRules.isGameOver("mated") } returns true

            service.generateForGame(1L) shouldBe 1

            saved.captured.single().solution shouldBe listOf("d1h5")
        }

        it("1수 메이트라도 메이트가 아닌 최선수의 승률이 80%를 넘으면 유일수가 아니다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = mate(1))
            // 메이트 vs +5(86.3%) — 메이트를 못 봐도 이긴다
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(mate(1), cp(500), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "mated"
            every { chessRules.isGameOver("mated") } returns true

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("1수 메이트가 여러 개면 메이트가 아닌 수 중 최선으로 판단한다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = mate(1))
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(mate(1), mate(1), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "mated"
            every { chessRules.isGameOver("mated") } returns true
            every { chessRules.nonMatingMoves("f2") } returns listOf("a2a3", "h2h3")

            // 메이트가 아닌 최선수 +1(59.1%) → 메이트를 찾아야 이긴다
            coEvery { chessEngine.evaluateAmong("f2", 18, listOf("a2a3", "h2h3")) } returns eval(cp(100), cp(0), "a2a3")
            service.generateForGame(1L) shouldBe 1
            saved.captured.single().solution shouldBe listOf("d1h5")

            // 메이트가 아닌 최선수 +6(90.1%) → 메이트를 못 봐도 이긴다
            coEvery { chessEngine.evaluateAmong("f2", 18, listOf("a2a3", "h2h3")) } returns eval(cp(600), cp(0), "a2a3")
            service.generateForGame(1L) shouldBe 0
        }

        it("모든 수가 1수 메이트면 퍼즐이 된다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = mate(1))
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(mate(1), mate(1), "d1h5")
            every { chessRules.applyUci("f2", "d1h5") } returns "mated"
            every { chessRules.isGameOver("mated") } returns true
            every { chessRules.nonMatingMoves("f2") } returns emptyList()

            service.generateForGame(1L) shouldBe 1

            coVerify(exactly = 0) { chessEngine.evaluateAmong(any(), any(), any()) }
        }

        it("도중에 내 차례 최선수가 유일하지 않으면 퍼즐을 버린다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = mate(2))
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(mate(2), cp(0), "m1")
            every { chessRules.applyUci("f2", "m1") } returns "a1"
            coEvery { chessEngine.evaluate("a1", 18) } returns eval(mate(1), mate(1), "r1")
            every { chessRules.applyUci("a1", "r1") } returns "b1"
            // 1수 메이트와 2수 메이트가 함께 있다 → 어느 쪽이든 이긴다
            coEvery { chessEngine.evaluate("b1", 18) } returns eval(mate(1), mate(2), "m2")
            every { chessRules.applyUci("b1", "m2") } returns "mated"
            every { chessRules.isGameOver("mated") } returns true

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }

        it("엔진이 15수 안 메이트를 다시 찾지 못하면 퍼즐을 버린다") {
            coEvery { analysisRepository.findByGameId(1L) } returns opportunity(before = cp(0), after = mate(3))
            // 유일수지만 메이트가 아니라 +9
            coEvery { chessEngine.evaluate("f2", 18) } returns eval(cp(900), cp(0), "m1")

            service.generateForGame(1L) shouldBe 0

            saved.captured.shouldBeEmpty()
        }
    }

    describe("테마") {
        it("상대 실수 직전 포지션·상대 실수·정답 라인으로 판정한 테마를 저장한다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "mistake", null)
            twoMoveLine("f2", first = "d1h5")
            every { themeTagger.tag("f1", "f7f6", listOf("d1h5", "r1", "m2")) } returns
                setOf(PuzzleTheme.FORK, PuzzleTheme.HANGING_PIECE)

            service.generateForGame(1L)

            saved.captured.single().themes shouldBe setOf(PuzzleTheme.FORK, PuzzleTheme.HANGING_PIECE)
        }

        it("상대가 차례를 넘길 수 있다면 크게 나아지는 후보가 있으면 ZUGZWANG") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "mistake", null)
            twoMoveLine("f2", first = "d1h5")
            every { themeTagger.zugzwangProbes("f2", listOf("d1h5", "r1", "m2")) } returns listOf(ZugzwangProbe("z", "zPass"))
            // 상대(흑): 둬야 하면 +5 로 백 승리(흑 13.7%) / 넘기면 0(흑 50%) → 36%p 차이
            coEvery { chessEngine.evaluate("z", 18) } returns eval(cp(500), cp(400), "e8d7")
            coEvery { chessEngine.evaluate("zPass", 18) } returns eval(cp(0), cp(0), "d5d6")

            service.generateForGame(1L)

            saved.captured.single().themes shouldBe setOf(PuzzleTheme.ZUGZWANG)
        }

        it("차례를 넘겨도 별 차이가 없으면 추크츠방이 아니다") {
            coEvery { analysisRepository.findByGameId(1L) } returns analysis(null, "blunder", "mistake", null)
            twoMoveLine("f2", first = "d1h5")
            every { themeTagger.zugzwangProbes("f2", listOf("d1h5", "r1", "m2")) } returns listOf(ZugzwangProbe("z", "zPass"))
            coEvery { chessEngine.evaluate("z", 18) } returns eval(cp(500), cp(400), "e8d7")
            coEvery { chessEngine.evaluate("zPass", 18) } returns eval(cp(450), cp(400), "d5d6")

            service.generateForGame(1L)

            saved.captured.single().themes.shouldBeEmpty()
        }
    }
})
