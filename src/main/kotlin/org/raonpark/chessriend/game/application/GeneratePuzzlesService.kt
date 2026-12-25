package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleKind
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.domain.puzzle.PuzzleRules
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.domain.puzzle.SolutionStep
import org.raonpark.chessriend.game.port.`in`.GeneratePuzzlesUseCase
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.game.port.out.PuzzleThemeTagger
import org.springframework.stereotype.Service
import java.time.Instant

private val log = KotlinLogging.logger {}

/**
 * 전술 퍼즐 생성 — 리체스 퍼즐 생성기를 옮긴 규칙([PuzzleRules]).
 *
 * 1) 소유자 색을 정한다(없으면 퍼즐 없음).
 * 2) 저장된 분석에서 **상대의 mistake/blunder** 를 고른다 — 그 직후 내 차례가 전술 기회 후보.
 * 3) 게임에서 반복된 장면, 캐슬링 권한이 보이는 것과 다른 장면은 뺀다.
 * 4) 저장된 평가(상대 수 직전·직후)와 기물 점수로 메이트 퍼즐인지 우세 퍼즐인지 정한다([PuzzleRules.startKind]).
 * 5) 엔진(MultiPV 2)으로 정답 수순을 만든다 — 메이트는 [mateLine], 우세는 [advantageLine].
 * 6) 정답 라인의 전술 테마를 판정한다 — 보드 기하는 [PuzzleThemeTagger], 추크츠방만 엔진(널 무브 비교).
 * 7) 실전에서 내가 둔 수의 분류로 찾음/놓침을 표시하고, 게임의 전술 퍼즐을 통째로 교체한다(내 실수 퍼즐은 그대로).
 */
@Service
class GeneratePuzzlesService(
    private val gameRepository: GameRepository,
    private val gameAnalysisRepository: GameAnalysisRepository,
    private val puzzleRepository: PuzzleRepository,
    private val chessEngine: ChessEngine,
    private val chessRules: ChessRules,
    private val puzzleThemeTagger: PuzzleThemeTagger,
    private val analysisActivity: AnalysisActivity,
) : GeneratePuzzlesUseCase {

    override suspend fun generateForGame(gameId: Long): Int {
        val game = gameRepository.findById(gameId) ?: return 0
        val analysis = gameAnalysisRepository.findByGameId(gameId) ?: return 0

        val puzzles = buildPuzzles(gameId, game, analysis)
        puzzleRepository.replaceForGame(gameId, PuzzleMode.TACTIC, puzzles)
        log.info { "puzzles generated: gameId=$gameId count=${puzzles.size}" }
        return puzzles.size
    }

    private suspend fun buildPuzzles(gameId: Long, game: Game, analysis: GameAnalysisData): List<Puzzle> {
        val ownerColor = game.ownerColor() ?: return emptyList()
        val moverIsWhite = ownerColor == Color.WHITE
        val sans = game.moves.map { it.san }
        val fens = chessRules.reconstructFens(sans)
        val evaluationsByIndex = analysis.evaluations.associateBy { it.moveIndex }

        val repeated = PuzzleRules.repeatedPositions(fens)

        val puzzles = ArrayList<Puzzle>()
        for (opponentEvaluation in analysis.evaluations) {
            currentCoroutineContext().ensureActive()
            val opponentClassification = opponentEvaluation.classification ?: continue
            if (!PuzzleRules.isOpportunity(opponentClassification)) continue

            val opponentIndex = opponentEvaluation.moveIndex
            if (game.moves.getOrNull(opponentIndex)?.color != ownerColor.opposite()) continue
            // 상대 실수 다음 수가 실전에서 둔 내 수. 게임이 거기서 끝났으면 비교할 수가 없으니 건너뛴다
            val myIndex = opponentIndex + 1
            if (game.moves.getOrNull(myIndex)?.color != ownerColor) continue
            val myEvaluation = evaluationsByIndex[myIndex] ?: continue
            val startFen = fens.getOrNull(myIndex) ?: continue
            if (myIndex in repeated || !chessRules.hasMaximumCastlingRights(startFen)) continue
            val kind = PuzzleRules.startKind(
                before = opponentEvaluation.evalBefore,
                after = opponentEvaluation.evalAfter,
                moverIsWhite = moverIsWhite,
                materialDiff = chessRules.materialDiff(startFen, ownerColor),
            ) ?: continue
            val lastMove = chessRules.analyzeMove(fens[opponentIndex], sans[opponentIndex])?.uci ?: continue

            val solution = when (kind) {
                PuzzleKind.MATE -> mateLine(startFen, moverIsWhite, analysis.depth)
                PuzzleKind.ADVANTAGE -> advantageLine(startFen, fens.take(myIndex), moverIsWhite, analysis.depth)
            }
            if (solution == null) {
                log.debug { "puzzle candidate rejected: kind=$kind fen=$startFen" }
                continue
            }
            val themes = puzzleThemeTagger.tag(fens[opponentIndex], lastMove, solution) +
                if (hasZugzwang(startFen, solution, moverIsWhite, analysis.depth)) setOf(PuzzleTheme.ZUGZWANG) else emptySet()

            puzzles += Puzzle(
                id = null,
                gameId = gameId,
                moveIndex = myIndex,
                color = ownerColor,
                fen = startFen,
                lastMove = lastMove,
                lastMoveSan = sans[opponentIndex],
                opponentClassification = opponentClassification,
                solution = solution,
                playedSan = sans[myIndex],
                foundInGame = PuzzleRules.isFoundInGame(myEvaluation.classification),
                themes = themes,
                createdAt = Instant.now(),
            )
        }
        return puzzles
    }

    /**
     * 메이트 퍼즐 정답(UCI, 리체스 `cook_mate`). 내 차례마다 유일수이고 15수 안 메이트가 이어져야 하며, 메이트로 끝난다.
     * 도중에 어긋나면 퍼즐이 아니다(null).
     */
    private suspend fun mateLine(startFen: String, moverIsWhite: Boolean, depth: Int): List<String>? {
        val moves = mutableListOf<String>()
        var fen = startFen
        while (!chessRules.isGameOver(fen)) {
            currentCoroutineContext().ensureActive()
            // 메이트가 15수 안이면 내 수 15개·상대 수 14개 안에 끝난다. 엔진 평가가 흔들려 길어지면 버린다(우리 쪽 안전장치)
            if (moves.size >= 2 * PuzzleRules.MATE_SOON) return null
            val eval = evaluate(fen, depth)
            if (moves.isEmpty() && eval.secondBest == null) return null // 합법 수가 하나뿐인 장면은 퍼즐이 아니다
            if (moves.size % 2 == 0) {
                if (!isValidAttack(fen, eval, moverIsWhite, depth)) return null
                if (!PuzzleRules.keepsMate(eval.best, moverIsWhite)) return null
            }
            val move = eval.bestMove ?: return null
            fen = chessRules.applyUci(fen, move) ?: return null
            moves += move
        }
        // 내 메이트로 끝나야 한다(상대 수 뒤에 게임이 끝나는 일은 없지만 홀수 길이를 지킨다)
        return moves.takeIf { it.size % 2 == 1 }
    }

    /**
     * 우세 퍼즐 정답(UCI, 리체스 `cook_advantage`). 내 차례가 유일수인 동안 이어 가고, 끝은 [PuzzleRules.finishAdvantageLine].
     * 도중에 내 평가가 +2 아래로 떨어지거나, 이미 나온 장면([history] = 게임에서 시작 장면 전까지)으로 돌아가면 퍼즐이 아니다(null).
     */
    private suspend fun advantageLine(startFen: String, history: List<String>, moverIsWhite: Boolean, depth: Int): List<String>? {
        val steps = mutableListOf<SolutionStep>()
        val previous = history.toMutableList()
        var fen = startFen
        while (true) {
            currentCoroutineContext().ensureActive()
            if (PuzzleRules.isRepetition(previous, fen)) return null
            // 리체스에는 없는 경우: 내 수로 메이트가 되면 거기서 끝낸다
            if (chessRules.isGameOver(fen)) break
            val eval = evaluate(fen, depth)
            if (steps.isEmpty() && eval.secondBest == null) return null // 합법 수가 하나뿐인 장면은 퍼즐이 아니다
            if (steps.size % 2 == 0 && !isValidAttack(fen, eval, moverIsWhite, depth)) break
            if (!PuzzleRules.keepsAdvantage(eval.best, moverIsWhite)) return null
            val move = eval.bestMove ?: break
            val next = chessRules.applyUci(fen, move) ?: break
            steps += SolutionStep(move, forced = eval.secondBest == null)
            previous += fen
            fen = next
        }
        return PuzzleRules.finishAdvantageLine(steps)
    }

    /** 내 차례 최선수가 유일한지. 1수 메이트가 여러 개면 메이트가 아닌 최선수를 따로 평가해 넘긴다 */
    private suspend fun isValidAttack(fen: String, eval: PositionEval, moverIsWhite: Boolean, depth: Int): Boolean {
        val bestNonMating = if (PuzzleRules.hasSeveralMatesInOne(eval, moverIsWhite)) {
            chessRules.nonMatingMoves(fen).takeIf { it.isNotEmpty() }?.let { evaluateAmong(fen, depth, it).best }
        } else {
            null
        }
        return PuzzleRules.isValidAttack(eval, moverIsWhite, bestNonMating)
    }

    /**
     * 내 수 직후 상대가 "두는 것 자체가 손해"인 순간이 있는지. 후보(체크 아님·합법 수 적음)만 엔진으로
     * 실제 차례 vs 차례를 넘긴 경우를 비교한다(리체스 방식).
     */
    private suspend fun hasZugzwang(startFen: String, solution: List<String>, moverIsWhite: Boolean, depth: Int): Boolean =
        puzzleThemeTagger.zugzwangProbes(startFen, solution).any { probe ->
            currentCoroutineContext().ensureActive()
            PuzzleRules.isZugzwang(
                toMove = evaluate(probe.fen, depth),
                passed = evaluate(probe.passedFen, depth),
                opponentIsWhite = !moverIsWhite,
            )
        }

    // 엔진 풀을 게임 분석과 함께 쓰므로, 포지션마다 사용자가 기다리는 분석에 자리를 먼저 내준다

    private suspend fun evaluate(fen: String, depth: Int): PositionEval {
        analysisActivity.awaitSpareEngine()
        return chessEngine.evaluate(fen, depth)
    }

    private suspend fun evaluateAmong(fen: String, depth: Int, moves: List<String>): PositionEval {
        analysisActivity.awaitSpareEngine()
        return chessEngine.evaluateAmong(fen, depth, moves)
    }
}
