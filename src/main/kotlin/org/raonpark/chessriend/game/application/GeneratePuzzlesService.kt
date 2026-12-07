package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleRules
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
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
 * 전술 퍼즐 생성 (규칙은 [PuzzleRules]).
 *
 * 1) 소유자 색을 정한다(없으면 퍼즐 없음).
 * 2) 저장된 분석에서 **상대의 mistake/blunder** 를 고른다 — 그 직후 내 차례가 전술 기회 후보.
 * 3) 그 포지션을 엔진으로 다시 평가해(MultiPV 2) 내가 유리해지는 유일수가 있는지 본다.
 * 4) 내 최선수 → 상대 최선 응수 → 내 차례가 또 유일수면 이어가기를 반복해 정답 라인을 만든다.
 * 5) 정답 라인의 전술 테마를 판정한다 — 보드 기하는 [PuzzleThemeTagger], 추크츠방만 엔진(널 무브 비교).
 * 6) 실전에서 내가 둔 수의 분류로 찾음/놓침을 표시하고, 게임의 퍼즐을 통째로 교체한다.
 */
@Service
class GeneratePuzzlesService(
    private val gameRepository: GameRepository,
    private val gameAnalysisRepository: GameAnalysisRepository,
    private val puzzleRepository: PuzzleRepository,
    private val chessEngine: ChessEngine,
    private val chessRules: ChessRules,
    private val puzzleThemeTagger: PuzzleThemeTagger,
) : GeneratePuzzlesUseCase {

    override suspend fun generateForGame(gameId: Long): Int {
        val game = gameRepository.findById(gameId) ?: return 0
        val analysis = gameAnalysisRepository.findByGameId(gameId) ?: return 0

        val puzzles = buildPuzzles(gameId, game, analysis)
        puzzleRepository.replaceForGame(gameId, puzzles)
        log.info { "puzzles generated: gameId=$gameId count=${puzzles.size}" }
        return puzzles.size
    }

    private suspend fun buildPuzzles(gameId: Long, game: Game, analysis: GameAnalysisData): List<Puzzle> {
        val ownerColor = game.ownerColor() ?: return emptyList()
        val moverIsWhite = ownerColor == Color.WHITE
        val sans = game.moves.map { it.san }
        val fens = chessRules.reconstructFens(sans)
        val evaluationsByIndex = analysis.evaluations.associateBy { it.moveIndex }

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
            val lastMove = chessRules.analyzeMove(fens[opponentIndex], sans[opponentIndex])?.uci ?: continue

            val solution = buildSolution(startFen, moverIsWhite, analysis.depth) ?: continue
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
     * [startFen] 에서 시작하는 정답 라인(UCI). 첫 수가 전술 퍼즐감이 아니면 null.
     * 항상 내 수로 끝나며, 내 차례에 여러 수가 비슷하게 좋아지면 그 직전에서 멈춘다.
     */
    private suspend fun buildSolution(startFen: String, moverIsWhite: Boolean, depth: Int): List<String>? {
        val first = chessEngine.evaluate(startFen, depth)
        if (!PuzzleRules.canStart(first, moverIsWhite)) {
            log.debug {
                val best = PuzzleRules.moverWin(first.best, moverIsWhite)
                val second = first.secondBest?.let { PuzzleRules.moverWin(it, moverIsWhite) }
                "puzzle candidate rejected: fen=$startFen bestWin=%.1f secondWin=%s".format(best, second?.let { "%.1f".format(it) })
            }
            return null
        }
        val firstMove = first.bestMove ?: return null
        var fen = chessRules.applyUci(startFen, firstMove) ?: return null

        val solution = mutableListOf(firstMove)
        while ((solution.size + 1) / 2 < PuzzleRules.MAX_PLAYER_MOVES) {
            currentCoroutineContext().ensureActive()
            if (chessRules.isGameOver(fen)) break

            val reply = chessEngine.evaluate(fen, depth).bestMove ?: break
            val afterReply = chessRules.applyUci(fen, reply) ?: break
            if (chessRules.isGameOver(afterReply)) break

            val mine = chessEngine.evaluate(afterReply, depth)
            if (!PuzzleRules.canContinue(mine, moverIsWhite)) break
            val myMove = mine.bestMove ?: break
            val afterMine = chessRules.applyUci(afterReply, myMove) ?: break

            solution += reply
            solution += myMove
            fen = afterMine
        }
        return solution
    }

    /**
     * 내 수 직후 상대가 "두는 것 자체가 손해"인 순간이 있는지. 후보(체크 아님·합법 수 적음)만 엔진으로
     * 실제 차례 vs 차례를 넘긴 경우를 비교한다(리체스 방식).
     */
    private suspend fun hasZugzwang(startFen: String, solution: List<String>, moverIsWhite: Boolean, depth: Int): Boolean =
        puzzleThemeTagger.zugzwangProbes(startFen, solution).any { probe ->
            currentCoroutineContext().ensureActive()
            PuzzleRules.isZugzwang(
                toMove = chessEngine.evaluate(probe.fen, depth),
                passed = chessEngine.evaluate(probe.passedFen, depth),
                opponentIsWhite = !moverIsWhite,
            )
        }
}
