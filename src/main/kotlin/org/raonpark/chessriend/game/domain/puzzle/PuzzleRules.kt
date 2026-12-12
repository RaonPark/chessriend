package org.raonpark.chessriend.game.domain.puzzle

import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.MoveClassifier
import org.raonpark.chessriend.game.domain.analysis.PositionEval

/**
 * 전술 퍼즐 생성 규칙 — 리체스 퍼즐 생성기(lichess-puzzler `generator/generator.py`, 커밋 1ed2a18)를 옮긴 순수 함수.
 *
 * - **후보**: 상대가 mistake/blunder 를 둔 직후의 내 차례(우리 규칙). 리체스는 한 게임에서 퍼즐을 하나만 내지만
 *   우리는 상대 실수마다 내므로, 같은 메이트 수순의 매 수가 퍼즐로 겹치지 않게 상대 실수에서만 찾는다.
 * - **시작**([startKind], `analyze_position`): 이미 기물로 앞서 있거나 이미 +3 넘게 이기던 장면은 뺀다.
 *   15수 안 메이트가 보이면 [PuzzleKind.MATE], 상대 수로 내 승률이 30%p 넘게 오르고 +2 이상이면 [PuzzleKind.ADVANTAGE]
 *   (+4 미만이면 내가 기물로 뒤진 장면만).
 * - **유일수**([isValidAttack]): 1·2순위 승률 차가 35%p 초과. 1수 메이트는 메이트가 아닌 최선수의 승률이 80% 이하일 때.
 * - **메이트 퍼즐**: 내 차례마다 유일수이고 15수 안 메이트가 유지돼야 한다. 아니면 퍼즐을 버린다. 메이트로 끝난다.
 * - **우세 퍼즐**: 유일수인 동안 이어 간다. 도중에 내 평가가 +2 아래로 떨어지면 버리고, 끝은 [finishAdvantageLine].
 * - **반복**: 게임에서 반복된 장면([repeatedPositions])과 정답 수순이 이미 나온 장면으로 돌아가는 경우([isRepetition])는 뺀다.
 *
 * 리체스와 다른 점: 엔진 깊이(리체스 50 / 우리는 분석 깊이), 엔드게임 테이블베이스 없음, 게임 수준(레이팅·시간)별
 * 걸러내기 없음(가장 높은 수준처럼 1수 메이트·내 수 2개 퍼즐 허용).
 *
 * 점수 비교는 리체스 `Score` 순서(내가 메이트 > 모든 cp > 내가 메이트당함)를 따른다.
 * 승률은 모두 **차례인 쪽(퍼즐을 푸는 쪽) 관점** 0..100 — 리체스 win_chances(-1..1)의 차 d 는 승률 50·d %p.
 */
object PuzzleRules {

    /** 전술 기회를 만드는 상대 수 분류 */
    val OPPORTUNITY_CLASSIFICATIONS: Set<String> = setOf("mistake", "blunder")

    /** 실전에서 내가 정답을 놓친 것으로 보는 내 수 분류 */
    private val MISSED_CLASSIFICATIONS: Set<String> = setOf("inaccuracy", "mistake", "blunder")

    /** 우세 퍼즐 하한(cp): 시작 평가와 정답 수순의 모든 장면에서 내 평가가 이 이상 (리체스 `Cp(200)`) */
    const val MIN_ADVANTAGE_CP = 200

    /** 이 미만(cp)의 우세 퍼즐은 내가 기물로 뒤진 장면에서만 낸다 (리체스 `Cp(400)`) */
    const val CLEAR_ADVANTAGE_CP = 400

    /** 상대 수 직전에 이미 이보다(cp) 이기고 있었으면 뺀다. 짧은 메이트는 예외 (리체스 `prev_score > Cp(300)`) */
    const val ALREADY_WINNING_CP = 300

    /** 메이트 퍼즐: 이 수 안의 메이트 (리체스 `mate_soon = Mate(15)`) */
    const val MATE_SOON = 15

    /** 시작: 상대 수로 내 승률이 이만큼(%p)보다 더 올라야 한다 (리체스 win_chances +0.6) */
    const val MIN_OPPORTUNITY_JUMP = 30.0

    /** 유일수: 1·2순위 승률 차가 이만큼(%p)보다 커야 한다 (리체스 win_chances +0.7) */
    const val MIN_UNIQUE_GAP = 35.0

    /** 1수 메이트: 메이트가 아닌 최선수의 승률(%)이 이 이하여야 유일하다 (리체스 `non_mate_win_threshold` 0.6) */
    const val MATE_IN_ONE_MAX_OTHER_WIN = 80.0

    /** 추크츠방: 상대가 차례를 넘길 수 있다면 상대 승률이 이만큼(%p) 이상 나아질 때 (리체스 0.3/2 = 15) */
    const val ZUGZWANG_MIN_GAP = 15.0

    /** 추크츠방 후보: 상대의 합법 수가 이 개수 이하일 때만 엔진으로 확인 (리체스와 같음) */
    const val ZUGZWANG_MAX_LEGAL_MOVES = 15

    /** 상대 수가 전술 기회 후보인지 */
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

    /**
     * 상대 수 직후 장면에서 퍼즐을 찾을지, 찾는다면 어느 방식인지 (리체스 `analyze_position`). 아니면 null.
     *
     * @param before 상대 수 직전 평가(백 관점) — 리체스 `prev_score`
     * @param after 상대 수 직후 평가(백 관점) — 리체스 `score`
     * @param materialDiff 상대 수 직후 내 기물 점수 − 상대 기물 점수 (폰 1·나이트 3·비숍 3·룩 5·퀸 9)
     */
    fun startKind(before: EvalScore, after: EvalScore, moverIsWhite: Boolean, materialDiff: Int): PuzzleKind? {
        if (isAbove(before, moverIsWhite, ALREADY_WINNING_CP) && !isMateWithin(after, moverIsWhite, MATE_SOON)) return null
        if (materialDiff > 0) return null
        if (isMateWithin(after, moverIsWhite, MATE_SOON - 1)) return PuzzleKind.MATE
        val jump = moverWin(after, moverIsWhite) - moverWin(before, moverIsWhite)
        if (!isAtLeast(after, moverIsWhite, MIN_ADVANTAGE_CP) || jump <= MIN_OPPORTUNITY_JUMP) return null
        if (!isAtLeast(after, moverIsWhite, CLEAR_ADVANTAGE_CP) && materialDiff > -1) return null
        return PuzzleKind.ADVANTAGE
    }

    /**
     * 내 차례 최선수가 유일한 이어가기인지 (리체스 `is_valid_attack`). 2순위가 없으면(합법 수 하나) 강제 수라 유일하다.
     *
     * @param bestNonMating 1·2순위가 모두 1수 메이트일 때([hasSeveralMatesInOne])만 쓴다. 메이트가 아닌 수 중 최선의 평가,
     *   메이트가 아닌 수가 없으면 null
     */
    fun isValidAttack(eval: PositionEval, moverIsWhite: Boolean, bestNonMating: EvalScore? = null): Boolean {
        val second = eval.secondBest ?: return true
        if (isValidMateInOne(eval, moverIsWhite, bestNonMating)) return true
        return moverWin(eval.best, moverIsWhite) - moverWin(second, moverIsWhite) > MIN_UNIQUE_GAP
    }

    /** 1순위와 2순위가 모두 1수 메이트인지 — 이때는 메이트가 아닌 최선수를 따로 평가해야 유일수를 판정할 수 있다 */
    fun hasSeveralMatesInOne(eval: PositionEval, moverIsWhite: Boolean): Boolean =
        isMateIn(eval.best, moverIsWhite, 1) && eval.secondBest?.let { isMateIn(it, moverIsWhite, 1) } == true

    /** 우세 퍼즐을 이어 갈 만큼 내 평가가 높은지 (리체스: `Cp(200)` 미만이면 퍼즐을 버린다) */
    fun keepsAdvantage(score: EvalScore, moverIsWhite: Boolean): Boolean =
        isAtLeast(score, moverIsWhite, MIN_ADVANTAGE_CP)

    /** 메이트 퍼즐을 이어 갈 만큼 메이트가 가까운지 (리체스: `mate_soon` 미만이면 퍼즐을 버린다) */
    fun keepsMate(score: EvalScore, moverIsWhite: Boolean): Boolean =
        isMateWithin(score, moverIsWhite, MATE_SOON)

    /**
     * 우세 퍼즐 정답 수순 끝 다듬기 (리체스 `analyze_position`). 상대 수로 끝나거나 마지막 내 수가 강제 수면 잘라낸다.
     * 내 수 하나만 남으면 퍼즐이 아니다(null).
     */
    fun finishAdvantageLine(steps: List<SolutionStep>): List<String>? {
        var end = steps.size
        while (end > 0 && (end % 2 == 0 || steps[end - 1].forced)) end--
        return if (end <= 1) null else steps.take(end).map { it.move }
    }

    /**
     * 게임에서 퍼즐 후보로 보지 않을 장면의 인덱스([fens] 기준) — 리체스 `analyze_game`.
     * 이미 나온 장면이 다시 나오면 그 장면부터, 되돌릴 수 없는 수(폰 수·잡기·캐슬링 권한 변화)가 나오기 전까지 뺀다.
     * 리체스처럼 시작 포지션([fens] 0번)은 비교 대상에 넣지 않는다.
     */
    fun repeatedPositions(fens: List<String>): Set<Int> {
        val skipped = HashSet<Int>()
        val seen = HashSet<String>()
        var skipping = false
        for (i in 1 until fens.size) {
            if (skipping) {
                if (!isIrreversible(fens[i - 1], fens[i])) {
                    skipped += i
                    continue
                }
                skipping = false
                seen.clear()
            }
            if (!seen.add(positionKey(fens[i]))) {
                skipping = true
                skipped += i
            }
        }
        return skipped
    }

    /** [fen] 장면이 [previous] 에 이미 나왔는지 (수 번호·50수 카운터는 보지 않는다) — 리체스 `is_repetition(2)` */
    fun isRepetition(previous: List<String>, fen: String): Boolean {
        val key = positionKey(fen)
        return previous.any { positionKey(it) == key }
    }

    /**
     * 추크츠방인지. 두 평가 모두 내 수 직후 상대 차례 포지션에 대한 것으로,
     * [toMove] = 상대가 실제로 둬야 할 때, [passed] = 상대가 차례를 넘겼다고 칠 때(널 무브).
     * "두는 것 자체가 손해" = 넘길 수 있다면 상대 승률이 [ZUGZWANG_MIN_GAP]%p 이상 좋아진다.
     */
    fun isZugzwang(toMove: PositionEval, passed: PositionEval, opponentIsWhite: Boolean): Boolean =
        moverWin(passed.best, opponentIsWhite) - moverWin(toMove.best, opponentIsWhite) >= ZUGZWANG_MIN_GAP

    /** 리체스 `is_valid_mate_in_one` */
    private fun isValidMateInOne(eval: PositionEval, moverIsWhite: Boolean, bestNonMating: EvalScore?): Boolean {
        if (!isMateIn(eval.best, moverIsWhite, 1)) return false
        val second = eval.secondBest ?: return true
        if (moverWin(second, moverIsWhite) <= MATE_IN_ONE_MAX_OTHER_WIN) return true
        if (!isMateIn(second, moverIsWhite, 1)) return false
        val other = bestNonMating ?: return true
        return moverWin(other, moverIsWhite) <= MATE_IN_ONE_MAX_OTHER_WIN
    }

    /** 차례인 쪽 관점 메이트 수. 양수 = 내가 메이트, 음수 = 내가 메이트당함, 메이트 평가가 아니면 null */
    private fun moverMate(score: EvalScore, moverIsWhite: Boolean): Int? =
        score.mate?.let { if (moverIsWhite) it else -it }

    private fun moverCp(score: EvalScore, moverIsWhite: Boolean): Int =
        (score.cp ?: 0).let { if (moverIsWhite) it else -it }

    private fun isMateIn(score: EvalScore, moverIsWhite: Boolean, moves: Int): Boolean =
        moverMate(score, moverIsWhite) == moves

    /** [moves] 수 안에 내가 메이트시키는지 */
    private fun isMateWithin(score: EvalScore, moverIsWhite: Boolean, moves: Int): Boolean =
        moverMate(score, moverIsWhite)?.let { it in 1..moves } == true

    /** 리체스 `score >= Cp(cp)` — 내가 메이트시키는 평가는 어떤 cp 보다 크다 */
    private fun isAtLeast(score: EvalScore, moverIsWhite: Boolean, cp: Int): Boolean =
        moverMate(score, moverIsWhite)?.let { it > 0 } ?: (moverCp(score, moverIsWhite) >= cp)

    /** 리체스 `score > Cp(cp)` */
    private fun isAbove(score: EvalScore, moverIsWhite: Boolean, cp: Int): Boolean =
        moverMate(score, moverIsWhite)?.let { it > 0 } ?: (moverCp(score, moverIsWhite) > cp)

    /** FEN 의 배치·차례·캐슬링·앙파상 칸 — 같은 장면인지 비교할 때 쓴다 */
    private fun positionKey(fen: String): String = fen.trim().split(" ").take(4).joinToString(" ")

    /** [before] → [after] 수가 되돌릴 수 없는 수인지: 50수 카운터가 0이 됐거나(폰 수·잡기) 캐슬링 권한이 바뀌었다 */
    private fun isIrreversible(before: String, after: String): Boolean {
        val beforeFields = before.trim().split(" ")
        val afterFields = after.trim().split(" ")
        return afterFields.getOrNull(4) == "0" || beforeFields.getOrNull(2) != afterFields.getOrNull(2)
    }
}
