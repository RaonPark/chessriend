package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.game.domain.puzzle.PuzzleAttempt
import org.raonpark.chessriend.game.port.`in`.RecordPuzzleAttemptUseCase
import org.raonpark.chessriend.game.port.out.PuzzleAttemptRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.shared.exception.PuzzleNotFoundException
import org.springframework.stereotype.Service

private val log = KotlinLogging.logger {}

@Service
class RecordPuzzleAttemptService(
    private val puzzleRepository: PuzzleRepository,
    private val puzzleAttemptRepository: PuzzleAttemptRepository,
) : RecordPuzzleAttemptUseCase {

    override suspend fun record(attempt: PuzzleAttempt) {
        if (!puzzleRepository.existsById(attempt.puzzleId)) throw PuzzleNotFoundException(attempt.puzzleId)
        val recorded = puzzleAttemptRepository.recordFirst(attempt)
        log.debug { "puzzle attempt: puzzleId=${attempt.puzzleId} outcome=${attempt.outcome} recorded=$recorded" }
    }
}
