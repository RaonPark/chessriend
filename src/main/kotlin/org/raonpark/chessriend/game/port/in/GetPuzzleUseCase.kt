package org.raonpark.chessriend.game.port.`in`

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.domain.puzzle.PuzzleWithGame

interface GetPuzzleUseCase {
    /**
     * 조건([filter])에 맞는 무작위 퍼즐 1개와 출처 게임. 퍼즐이 없으면 null.
     * [PuzzleFilter.excludeId](직전 퍼즐)는 가능하면 피한다 — 남은 퍼즐이 그것 하나뿐이면 그대로 낸다.
     */
    suspend fun getRandom(filter: PuzzleFilter): PuzzleWithGame?

    /** 퍼즐 수(전체·방문자가 안 푼 수). [theme] 이 있으면 그 테마 퍼즐만 */
    suspend fun count(theme: PuzzleTheme?, visitorId: VisitorId?): PuzzleCount

    /** 모든 테마의 퍼즐 수 — [PuzzleTheme] 선언 순서, 퍼즐이 없는 테마는 0 */
    suspend fun countByTheme(visitorId: VisitorId?): Map<PuzzleTheme, PuzzleCount>
}
