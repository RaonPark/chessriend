package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme

/**
 * 전술 퍼즐 테마 판정 포트 — 정답 라인을 보드 위에서 따라가며 기물 배치로 테마를 고른다.
 * 엔진이 필요한 [PuzzleTheme.ZUGZWANG] 은 [zugzwangProbes] 로 후보 포지션만 내주고, 판정은 애플리케이션이 엔진으로 한다.
 */
interface PuzzleThemeTagger {
    /**
     * @param fenBeforeLastMove 상대 실수 직전 포지션 (사잇수 판정에 상대가 무엇을 잡았는지 필요)
     * @param lastMove 상대의 실수 (UCI)
     * @param solution 정답 라인 (UCI, 내 수로 시작·끝)
     * @return 해당하는 테마들(추크츠방 제외). 라인을 재생할 수 없으면 빈 집합
     */
    fun tag(fenBeforeLastMove: String, lastMove: String, solution: List<String>): Set<PuzzleTheme>

    /**
     * 추크츠방 후보 — 내 수 직후(상대 차례) 포지션 중 상대가 체크가 아니고 둘 수 있는 수가 적은 것과,
     * 같은 포지션에서 상대가 차례를 넘겼다고 친 포지션(널 무브).
     *
     * @param fen 퍼즐 시작 포지션 (내 차례)
     */
    fun zugzwangProbes(fen: String, solution: List<String>): List<ZugzwangProbe>
}

/**
 * @property fen 상대가 둬야 하는 포지션
 * @property passedFen 상대가 차례를 넘겨 다시 내 차례인 포지션
 */
data class ZugzwangProbe(val fen: String, val passedFen: String)
