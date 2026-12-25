package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleCounts
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.domain.puzzle.PuzzleScope
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme

interface PuzzleRepository {
    /**
     * [gameId] 게임의 [mode] 종류 퍼즐을 [puzzles]로 맞추고 그 종류의 "생성 완료"를 표시한다(한 트랜잭션).
     * 같은 자리(`moveIndex`)의 퍼즐은 **ID를 유지한 채 내용만 갱신**하고(풀이 기록 보존), 빠진 자리의 퍼즐만 지운다.
     * 다른 종류의 퍼즐은 건드리지 않는다.
     * 퍼즐이 0개여도 완료 표시는 남는다 → 서버 시작 시 백필이 다시 처리하지 않는다.
     */
    suspend fun replaceForGame(gameId: Long, mode: PuzzleMode, puzzles: List<Puzzle>)

    /** 조건([filter])에 맞는 무작위 퍼즐 1개. 없으면 null */
    suspend fun findRandom(filter: PuzzleFilter): Puzzle?

    suspend fun existsById(id: Long): Boolean

    /** [scope] 안의 퍼즐 수. [visitorId] 가 있으면 그 방문자가 안 푼 수도 함께 (없으면 전체 = 남은 수) */
    suspend fun count(scope: PuzzleScope, visitorId: VisitorId?): PuzzleCount

    /** 전술 퍼즐의 테마별 수 (퍼즐이 있는 테마만). 한 퍼즐이 여러 테마에 세어질 수 있다 */
    suspend fun countByTheme(visitorId: VisitorId?): Map<PuzzleTheme, PuzzleCount>

    /** 내 실수 퍼즐 수 — 전체, 내 수 분류별, 장면 단계별 (퍼즐이 있는 칸만) */
    suspend fun countMistakes(visitorId: VisitorId?): MistakePuzzleCounts

    /**
     * [mode] 종류의 퍼즐을 만들어야 하는 게임 ID — 분석은 있는데 생성 완료 표시가 없거나, 표시가 분석보다 오래됐다.
     * 최근에 분석한 게임부터 [limit] 개까지. [excluding] 은 뺀다.
     */
    suspend fun findGameIdsPendingGeneration(mode: PuzzleMode, limit: Int, excluding: Set<Long> = emptySet()): List<Long>
}
