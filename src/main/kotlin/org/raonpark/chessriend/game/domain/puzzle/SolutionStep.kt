package org.raonpark.chessriend.game.domain.puzzle

/**
 * 우세 퍼즐 정답 수순의 한 수.
 *
 * @property move 둔 수(UCI)
 * @property forced 그 장면에서 합법 수가 이 수 하나뿐이었는지(엔진 2순위가 없음). 마지막 내 수가 강제 수면 잘라낸다
 */
data class SolutionStep(
    val move: String,
    val forced: Boolean,
)
