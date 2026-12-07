package org.raonpark.chessriend.game.domain.puzzle

import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.MoveClassifier
import org.raonpark.chessriend.game.domain.analysis.PositionEval

/**
 * 전술 퍼즐 생성 규칙 (리체스 퍼즐 방식, 순수 함수).
 *
 * - **전술 기회**: 상대가 mistake/blunder 를 둔 직후의 내 차례. 수비하다 놓친 장면(예: 1수 메이트 허용)은
 *   전술 퍼즐이 아니다 — 그런 장면은 "내 실수에서 배우기"의 몫.
 * - **내가 유리**: 최선수를 두면 내 승률이 [MIN_ADVANTAGE_WIN]% 이상(약 +2.3 이상, 또는 메이트).
 * - **유일수**: 엔진 1순위가 2순위보다 Win% [MIN_UNIQUE_GAP]%p 이상 좋아야 한다(= 다른 수는 전부 실수급).
 *   첫 수부터 유일수여야 퍼즐이 되고, 이후 내 차례마다 유일수일 때만 이어간다.
 * - **종료**: 내 차례에서 여러 수가 비슷하게 좋으면("어떤 수를 둬도 우세 유지") 그 직전 내 수에서 성공으로 끝낸다.
 *   그래서 퍼즐은 항상 내 수로 끝나고, 최대 [MAX_PLAYER_MOVES]수까지만 잇는다.
 * - **메이트 예외**: 1수 메이트가 있으면 메이트 수가 여러 개여도 퍼즐 단계로 인정한다. 메이트로 퍼즐이 끝나므로
 *   (프론트가 다른 메이트 수도 정답 처리) 갈래가 생기지 않는다.
 *
 * 승률은 모두 **차례인 쪽(퍼즐을 푸는 쪽) 관점** 0..100.
 */
object PuzzleRules {

    /** 전술 기회를 만드는 상대 수 분류 */
    val OPPORTUNITY_CLASSIFICATIONS: Set<String> = setOf("mistake", "blunder")

    /** 실전에서 내가 정답을 놓친 것으로 보는 내 수 분류 */
    private val MISSED_CLASSIFICATIONS: Set<String> = setOf("inaccuracy", "mistake", "blunder")

    /** 내 수 최대 개수 (상대 응수 포함 최대 5수) */
    const val MAX_PLAYER_MOVES = 3

    /** 유일수: 1·2순위 Win% 차이 하한(%p). Mistake 기준(20)과 같다 — 2순위를 두면 "실수"가 되는 수준 */
    const val MIN_UNIQUE_GAP = MoveClassifier.ONLY_MIN_WIN_GAP

    /** 내가 유리: 최선수를 두면 이 승률(%) 이상 — 약 +2.3 (230cp) */
    const val MIN_ADVANTAGE_WIN = 70.0

    /** 추크츠방: 상대가 차례를 넘길 수 있다면 상대 승률이 이만큼(%p) 이상 나아질 때 (리체스 0.3/2 = 15) */
    const val ZUGZWANG_MIN_GAP = 15.0

    /** 추크츠방 후보: 상대의 합법 수가 이 개수 이하일 때만 엔진으로 확인 (리체스와 같음) */
    const val ZUGZWANG_MAX_LEGAL_MOVES = 15

    /** 상대 수가 전술 기회를 만들었는지 */
    fun isOpportunity(opponentClassification: String?): Boolean =
        opponentClassification in OPPORTUNITY_CLASSIFICATIONS

    /**
     * 실전에서 내가 정답을 찾았는지. 첫 수가 유일수인 포지션이라 실수 계열이 아닌 수는 곧 정답(또는 다른 메이트)이다.
     */
    fun isFoundInGame(myClassification: String?): Boolean = myClassification !in MISSED_CLASSIFICATIONS

    /** 백 관점 평가 → 차례인 쪽 관점 승률 */
    fun moverWin(score: EvalScore, moverIsWhite: Boolean): Double {
        val whiteWin = MoveClassifier.winPercent(MoveClassifier.evalToCp(score))
        return if (moverIsWhite) whiteWin else 100.0 - whiteWin
    }

    /** 차례인 쪽이 1수 메이트를 갖고 있는지 */
    fun isMateInOne(eval: PositionEval, moverIsWhite: Boolean): Boolean =
        eval.best.mate == if (moverIsWhite) 1 else -1

    /**
     * 1순위만 좋은 수인지. 2순위가 없으면(합법 수가 하나) 강제 수이므로 true.
     */
    fun isUniqueBest(eval: PositionEval, moverIsWhite: Boolean): Boolean {
        val second = eval.secondBest ?: return true
        return moverWin(eval.best, moverIsWhite) - moverWin(second, moverIsWhite) >= MIN_UNIQUE_GAP
    }

    /**
     * 상대 실수 직후 포지션에서 퍼즐을 시작할 수 있는지.
     * - 최선수가 있어야 하고, 합법 수가 둘 이상이어야 한다(강제 수는 퍼즐이 아니다)
     * - 최선수를 두면 내가 유리([MIN_ADVANTAGE_WIN])
     * - 1수 메이트이거나 유일수
     */
    fun canStart(eval: PositionEval, moverIsWhite: Boolean): Boolean {
        if (eval.bestMove == null || eval.secondBest == null) return false
        if (moverWin(eval.best, moverIsWhite) < MIN_ADVANTAGE_WIN) return false
        return isMateInOne(eval, moverIsWhite) || isUniqueBest(eval, moverIsWhite)
    }

    /**
     * 상대 응수 뒤 내 차례에서 퍼즐을 이어갈지. 아니면 직전 내 수에서 퍼즐이 끝난다.
     */
    fun canContinue(eval: PositionEval, moverIsWhite: Boolean): Boolean {
        if (eval.bestMove == null) return false
        return isMateInOne(eval, moverIsWhite) || isUniqueBest(eval, moverIsWhite)
    }

    /**
     * 추크츠방인지. 두 평가 모두 내 수 직후 상대 차례 포지션에 대한 것으로,
     * [toMove] = 상대가 실제로 둬야 할 때, [passed] = 상대가 차례를 넘겼다고 칠 때(널 무브).
     * "두는 것 자체가 손해" = 넘길 수 있다면 상대 승률이 [ZUGZWANG_MIN_GAP]%p 이상 좋아진다.
     */
    fun isZugzwang(toMove: PositionEval, passed: PositionEval, opponentIsWhite: Boolean): Boolean =
        moverWin(passed.best, opponentIsWhite) - moverWin(toMove.best, opponentIsWhite) >= ZUGZWANG_MIN_GAP
}
