package org.raonpark.chessriend.game.domain.puzzle

import org.raonpark.chessriend.game.domain.Color
import java.time.Instant

/**
 * 전술 퍼즐 — 내 게임에서 상대가 실수한 직후, 내가 유리해지는 전술 기회가 있던 포지션.
 * 실전에서 찾았든 놓쳤든 저장한다. 게임에 종속되며 게임이 지워지면 함께 지워진다(DB FK CASCADE).
 *
 * @property moveIndex 퍼즐 자리에서 실전에 둔 내 수의 메인라인 인덱스(0-based ply). `game.moves[moveIndex]`
 * @property color 퍼즐을 푸는 쪽(= 소유자 색, 시작 포지션의 차례)
 * @property fen 시작 포지션 — 상대 실수 직후, 내 차례
 * @property lastMove 상대의 실수(UCI). 보드 강조용
 * @property lastMoveSan 상대의 실수(SAN)
 * @property opponentClassification 상대 실수의 분류 — "mistake" | "blunder"
 * @property solution 정답 수열(UCI). 내 수 → 상대 응수 → 내 수 … 로 번갈아 가며 **항상 내 수로 끝난다**(홀수 길이)
 * @property playedSan 실전에서 내가 둔 수(SAN)
 * @property foundInGame 실전에서 정답을 찾았는지
 * @property themes 정답 라인의 전술 테마(보드 기하·엔진으로 판정). 어느 테마에도 안 걸리면 비어 있다
 */
data class Puzzle(
    val id: Long?,
    val gameId: Long,
    val moveIndex: Int,
    val color: Color,
    val fen: String,
    val lastMove: String,
    val lastMoveSan: String,
    val opponentClassification: String,
    val solution: List<String>,
    val playedSan: String,
    val foundInGame: Boolean,
    val themes: Set<PuzzleTheme> = emptySet(),
    val createdAt: Instant,
) {
    init {
        require(solution.isNotEmpty()) { "Puzzle solution must not be empty" }
        require(solution.size % 2 == 1) { "Puzzle solution must end with the solver's move: $solution" }
        require(PuzzleRules.isOpportunity(opponentClassification)) {
            "Unexpected opponent classification: $opponentClassification"
        }
    }

    /** 푸는 쪽이 둬야 하는 수의 개수 */
    val playerMoveCount: Int get() = (solution.size + 1) / 2
}
