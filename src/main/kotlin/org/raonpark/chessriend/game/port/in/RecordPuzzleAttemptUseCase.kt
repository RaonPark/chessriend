package org.raonpark.chessriend.game.port.`in`

import org.raonpark.chessriend.game.domain.puzzle.PuzzleAttempt

interface RecordPuzzleAttemptUseCase {
    /**
     * 퍼즐 결과를 기록한다 — 이후 그 방문자에게 이 퍼즐을 다시 내지 않는다. 첫 기록만 남는다(이미 있으면 무시).
     * 퍼즐이 없으면 [org.raonpark.chessriend.shared.exception.PuzzleNotFoundException].
     */
    suspend fun record(attempt: PuzzleAttempt)
}
