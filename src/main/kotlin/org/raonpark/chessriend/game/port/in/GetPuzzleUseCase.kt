package org.raonpark.chessriend.game.port.`in`

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleCounts
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleScope
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.domain.puzzle.PuzzleWithGame

interface GetPuzzleUseCase {
    /**
     * 조건([filter])에 맞는 무작위 퍼즐 1개와 출처 게임. 퍼즐이 없으면 null.
     * [PuzzleFilter.excludeId](직전 퍼즐)는 가능하면 피한다 — 남은 퍼즐이 그것 하나뿐이면 그대로 낸다.
     */
    suspend fun getRandom(filter: PuzzleFilter): PuzzleWithGame?

    /** [scope] 안의 퍼즐 수(전체·방문자가 안 푼 수) */
    suspend fun count(scope: PuzzleScope, visitorId: VisitorId?): PuzzleCount

    /** 전술 퍼즐의 모든 테마별 수 — [PuzzleTheme] 선언 순서, 퍼즐이 없는 테마는 0 */
    suspend fun countByTheme(visitorId: VisitorId?): Map<PuzzleTheme, PuzzleCount>

    /** 내 실수 퍼즐 수 — 분류("blunder", "mistake" 순)와 장면 단계(선언 순서)를 모두 채우고, 없는 칸은 0 */
    suspend fun countMistakes(visitorId: VisitorId?): MistakePuzzleCounts
}
