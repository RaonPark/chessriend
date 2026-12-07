package org.raonpark.chessriend.game.application

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.domain.puzzle.PuzzleWithGame
import org.raonpark.chessriend.game.port.`in`.GetPuzzleUseCase
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.springframework.stereotype.Service

@Service
class GetPuzzleService(
    private val puzzleRepository: PuzzleRepository,
    private val gameRepository: GameRepository,
) : GetPuzzleUseCase {

    override suspend fun getRandom(filter: PuzzleFilter): PuzzleWithGame? {
        // 직전 퍼즐을 빼고 고르되, 남은 게 그것 하나뿐이면 그대로 낸다 (테마·안 푼 퍼즐 조건은 유지)
        val puzzle = filter.excludeId?.let { puzzleRepository.findRandom(filter) }
            ?: puzzleRepository.findRandom(filter.copy(excludeId = null))
            ?: return null
        // 퍼즐은 게임 FK CASCADE 라 게임이 없을 수 없지만, 조회 사이에 지워졌다면 퍼즐 없음으로 본다
        val game = gameRepository.findById(puzzle.gameId) ?: return null
        return PuzzleWithGame(puzzle = puzzle, game = game)
    }

    override suspend fun count(theme: PuzzleTheme?, visitorId: VisitorId?): PuzzleCount =
        puzzleRepository.count(theme, visitorId)

    override suspend fun countByTheme(visitorId: VisitorId?): Map<PuzzleTheme, PuzzleCount> {
        val counts = puzzleRepository.countByTheme(visitorId)
        return PuzzleTheme.entries.associateWith { counts[it] ?: PuzzleCount(total = 0, remaining = 0) }
    }
}
