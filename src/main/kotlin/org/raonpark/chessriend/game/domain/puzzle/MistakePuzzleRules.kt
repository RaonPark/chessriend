package org.raonpark.chessriend.game.domain.puzzle

import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.EngineLine
import org.raonpark.chessriend.game.domain.analysis.MoveClassifier

/** 내 실수 퍼즐 후보 수의 판정 — 생성할 때 굳혀 둔다 */
enum class CandidateGrade {
    /** 정답 (엔진 1순위) */
    BEST,

    /** 최선수는 아니지만 괜찮은 수 — 풀 때 「더 좋은 수가 있습니다」로 되돌린다 */
    GOOD,

    /** 실패 */
    BAD,
}

/**
 * 내 실수 퍼즐의 엔진 후보 수 하나.
 *
 * @property move 후보 수(UCI)
 * @property score 이 수를 둔 뒤의 평가(백 관점)
 */
data class MistakeCandidate(
    val move: String,
    val score: EvalScore,
    val grade: CandidateGrade,
)

/**
 * 내 실수 퍼즐 출제 규칙. 승률은 [MoveClassifier.winPercent]로 계산하고 모두 **푸는 쪽 관점**이다.
 *
 * - 대상: 실전에서 내가 둔 수의 분류가 실수·블런더 (부정확한 수는 내지 않는다)
 * - 정답: 엔진 최선수 하나
 * - 최선보다 승률 [GOOD_MAX_LOSS]%p 미만 손해인 수는 실패가 아니라 다시 찾게 한다 (실전이었다면 `?`·`??`가 붙지 않을 수)
 * - 1·2순위 승률 차가 [MIN_BEST_GAP]%p 미만이면 사실상 동률이라 최선수를 하나로 정할 수 없다 → 내지 않는다
 * - 실전에서 둔 수는 순위와 상관없이 실패
 */
object MistakePuzzleRules {
    /** 생성 때 평가하는 후보 수 (MultiPV) */
    const val CANDIDATE_COUNT = 5

    /** 1·2순위 승률 차가 이보다 작으면(%p) 출제하지 않는다 */
    const val MIN_BEST_GAP = 3.0

    /** 최선보다 승률 손해가 이보다 작으면(%p) [CandidateGrade.GOOD] — [MoveClassifier.classifyMove]의 mistake 경계와 같다 */
    const val GOOD_MAX_LOSS = 20.0

    /** 저장하는 정답 수순의 최대 길이 (ply) */
    const val BEST_LINE_MAX = 10

    /** 출제 대상인 내 수 분류 — 화면의 「종류별」 순서(블런더 먼저) */
    val CLASSIFICATIONS = listOf("blunder", "mistake")

    /** 실전에서 둔 내 수의 분류가 출제 대상인지 */
    fun isTarget(classification: String?): Boolean = classification in CLASSIFICATIONS

    /**
     * 후보 수를 판정한다. 출제하지 않을 장면이면 null.
     *
     * - 후보가 2개 미만(합법 수 하나뿐)
     * - 실전 수([playedMove])가 엔진 1순위 — 깊게 보니 실수가 아니었다
     * - 1·2순위 승률 차가 [MIN_BEST_GAP] 미만
     *
     * @param lines 엔진 후보(1순위부터, 점수는 백 관점)
     * @param moverIsWhite 푸는 쪽이 백인지
     */
    fun grade(lines: List<EngineLine>, playedMove: String, moverIsWhite: Boolean): List<MistakeCandidate>? {
        if (lines.size < 2) return null
        if (lines.first().move == playedMove) return null
        val wins = lines.map { winFor(it.score, moverIsWhite) }
        val best = wins.first()
        if (best - wins[1] < MIN_BEST_GAP) return null
        return lines.mapIndexed { i, line ->
            val grade = when {
                i == 0 -> CandidateGrade.BEST
                line.move == playedMove -> CandidateGrade.BAD
                best - wins[i] < GOOD_MAX_LOSS -> CandidateGrade.GOOD
                else -> CandidateGrade.BAD
            }
            MistakeCandidate(move = line.move, score = line.score, grade = grade)
        }
    }

    private fun winFor(score: EvalScore, moverIsWhite: Boolean): Double {
        val whiteCp = MoveClassifier.evalToCp(score)
        return MoveClassifier.winPercent(if (moverIsWhite) whiteCp else -whiteCp)
    }
}
