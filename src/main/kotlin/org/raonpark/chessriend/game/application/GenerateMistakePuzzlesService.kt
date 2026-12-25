package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.analysis.GamePhaseDivider
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleRules
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.port.`in`.GenerateMistakePuzzlesUseCase
import org.raonpark.chessriend.game.port.out.CandidateEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.springframework.stereotype.Service
import java.time.Instant

private val log = KotlinLogging.logger {}

/**
 * 내 실수 퍼즐 생성 ([MistakePuzzleRules]).
 *
 * 1) 소유자 색을 정한다(없으면 퍼즐 없음).
 * 2) 저장된 분석에서 **내 수 중 실수·블런더**를 고른다. 시작 장면은 그 수 직전(내 차례)이다.
 * 3) 깊은 엔진([CandidateEngine])으로 후보 수를 평가하고 정답·좋은 수·실패를 굳혀 둔다.
 *    1·2순위가 사실상 동률이거나, 깊게 보니 실전 수가 최선수였으면 내지 않는다.
 * 4) 장면 단계(오프닝·미들게임·엔드게임)를 [GamePhaseDivider]로 매긴다.
 * 5) 게임의 내 실수 퍼즐을 통째로 교체한다(전술 퍼즐은 그대로).
 */
@Service
class GenerateMistakePuzzlesService(
    private val gameRepository: GameRepository,
    private val gameAnalysisRepository: GameAnalysisRepository,
    private val puzzleRepository: PuzzleRepository,
    private val candidateEngine: CandidateEngine,
    private val chessRules: ChessRules,
) : GenerateMistakePuzzlesUseCase {

    override suspend fun generateForGame(gameId: Long): Int {
        val game = gameRepository.findById(gameId) ?: return 0
        val analysis = gameAnalysisRepository.findByGameId(gameId) ?: return 0

        val puzzles = buildPuzzles(gameId, game, analysis)
        puzzleRepository.replaceForGame(gameId, PuzzleMode.MISTAKE, puzzles)
        log.info { "mistake puzzles generated: gameId=$gameId count=${puzzles.size}" }
        return puzzles.size
    }

    private suspend fun buildPuzzles(gameId: Long, game: Game, analysis: GameAnalysisData): List<Puzzle> {
        val ownerColor = game.ownerColor() ?: return emptyList()
        val moverIsWhite = ownerColor == Color.WHITE
        val sans = game.moves.map { it.san }
        val fens = chessRules.reconstructFens(sans)
        val division = GamePhaseDivider.divide(fens)

        val puzzles = ArrayList<Puzzle>()
        for (evaluation in analysis.evaluations) {
            currentCoroutineContext().ensureActive()
            val classification = evaluation.classification
            if (!MistakePuzzleRules.isTarget(classification)) continue
            val index = evaluation.moveIndex
            if (game.moves.getOrNull(index)?.color != ownerColor) continue
            // 첫 수는 실수가 될 수 없지만(승률 20%p 손해가 안 나온다), 직전 상대 수가 없으면 보드 강조를 못 하니 건너뛴다
            if (index == 0) continue
            val startFen = fens.getOrNull(index) ?: continue
            val playedMove = chessRules.analyzeMove(startFen, sans[index])?.uci ?: continue
            val lastMove = chessRules.analyzeMove(fens[index - 1], sans[index - 1])?.uci ?: continue

            val candidates = candidateEngine.analyze(startFen)
            val graded = MistakePuzzleRules.grade(candidates.lines, playedMove, moverIsWhite)
            if (graded == null) {
                log.debug { "mistake puzzle candidate rejected: gameId=$gameId moveIndex=$index fen=$startFen" }
                continue
            }

            puzzles += Puzzle(
                id = null,
                gameId = gameId,
                mode = PuzzleMode.MISTAKE,
                moveIndex = index,
                color = ownerColor,
                fen = startFen,
                lastMove = lastMove,
                lastMoveSan = sans[index - 1],
                opponentClassification = null,
                solution = listOf(graded.first().move),
                playedSan = sans[index],
                foundInGame = false,
                playedClassification = classification,
                phase = division.phaseAt(index),
                candidates = graded,
                bestLine = candidates.lines.first().pv.take(MistakePuzzleRules.BEST_LINE_MAX),
                createdAt = Instant.now(),
            )
        }
        return puzzles
    }
}
