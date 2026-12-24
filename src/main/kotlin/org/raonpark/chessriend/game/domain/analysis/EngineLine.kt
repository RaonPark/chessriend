package org.raonpark.chessriend.game.domain.analysis

import org.raonpark.chessriend.game.domain.EvalScore

/**
 * 엔진 후보 수 하나 — MultiPV 한 줄.
 *
 * @property move 후보 수(UCI)
 * @property score 이 수를 둔 뒤의 평가(**백 관점**)
 * @property pv 이 수부터 이어지는 엔진 수순(UCI). 첫 수는 [move]
 */
data class EngineLine(
    val move: String,
    val score: EvalScore,
    val pv: List<String>,
) {
    init {
        require(pv.firstOrNull() == move) { "pv must start with the candidate move: $move / $pv" }
    }
}

/**
 * 한 장면의 후보 수들.
 *
 * @property lines 1순위부터. 합법 수가 요청한 수보다 적으면 그만큼만 있다
 * @property depth 실제로 계산을 마친 깊이 (시간 상한에 걸리면 요청한 깊이보다 얕다)
 */
data class CandidateAnalysis(
    val lines: List<EngineLine>,
    val depth: Int,
)
