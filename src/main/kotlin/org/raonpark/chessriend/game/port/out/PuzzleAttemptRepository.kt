package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.puzzle.PuzzleAttempt

interface PuzzleAttemptRepository {
    /**
     * 풀이 기록을 남긴다. 그 방문자의 그 퍼즐 기록이 이미 있거나 퍼즐이 없으면 아무것도 하지 않는다.
     * @return 새로 기록했는지
     */
    suspend fun recordFirst(attempt: PuzzleAttempt): Boolean
}
