package org.raonpark.chessriend.game.domain.puzzle

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.EngineLine

/**
 * 승률(백 관점 cp → 푸는 쪽): +400 ≈ 81.4, +300 ≈ 75.1, +250 ≈ 71.5, +200 ≈ 67.6, +100 ≈ 59.1, +90 ≈ 58.2, 0 = 50
 */
class MistakePuzzleRulesTest : DescribeSpec({

    fun line(move: String, cp: Int? = null, mate: Int? = null) =
        EngineLine(move = move, score = EvalScore(cp = cp, mate = mate), pv = listOf(move))

    describe("isTarget") {
        it("실수·블런더만 출제한다 — 부정확한 수는 내지 않는다") {
            MistakePuzzleRules.isTarget("blunder") shouldBe true
            MistakePuzzleRules.isTarget("mistake") shouldBe true
            MistakePuzzleRules.isTarget("inaccuracy") shouldBe false
            MistakePuzzleRules.isTarget(null) shouldBe false
        }
    }

    describe("grade") {
        val lines = listOf(line("e2e4", 400), line("d2d4", 250), line("a2a3", 200), line("g1f3", 0))

        it("1순위는 정답, 최선보다 20%p 미만 손해는 GOOD, 그 이상은 BAD") {
            MistakePuzzleRules.grade(lines, playedMove = "h2h4", moverIsWhite = true)!!.map { it.move to it.grade } shouldBe listOf(
                "e2e4" to CandidateGrade.BEST,
                "d2d4" to CandidateGrade.GOOD,
                "a2a3" to CandidateGrade.GOOD,
                "g1f3" to CandidateGrade.BAD,
            )
        }

        it("실전에서 둔 수는 손해가 작아도 BAD") {
            MistakePuzzleRules.grade(lines, playedMove = "a2a3", moverIsWhite = true)!!
                .first { it.move == "a2a3" }.grade shouldBe CandidateGrade.BAD
        }

        it("후보 점수는 엔진 평가(백 관점) 그대로 담는다") {
            MistakePuzzleRules.grade(lines, playedMove = "h2h4", moverIsWhite = true)!!.first().score shouldBe EvalScore(cp = 400)
        }

        it("흑 차례면 흑 관점 승률로 판정한다") {
            val black = listOf(line("e7e5", -400), line("d7d5", -250), line("g8f6", 0))
            MistakePuzzleRules.grade(black, playedMove = "h7h5", moverIsWhite = false)!!.map { it.grade } shouldBe
                listOf(CandidateGrade.BEST, CandidateGrade.GOOD, CandidateGrade.BAD)
        }

        it("메이트 점수도 승률로 바꿔 비교한다") {
            val mate = listOf(line("d1h5", mate = 2), line("e2e4", 300))
            MistakePuzzleRules.grade(mate, playedMove = "a2a3", moverIsWhite = true)!!.map { it.grade } shouldBe
                listOf(CandidateGrade.BEST, CandidateGrade.BAD)
        }

        it("1·2순위 승률 차가 3%p 미만이면 출제하지 않는다") {
            MistakePuzzleRules.grade(listOf(line("e2e4", 100), line("d2d4", 90)), "a2a3", moverIsWhite = true).shouldBeNull()
        }

        it("실전 수가 엔진 1순위면 출제하지 않는다") {
            MistakePuzzleRules.grade(lines, playedMove = "e2e4", moverIsWhite = true).shouldBeNull()
        }

        it("후보가 하나뿐이면 출제하지 않는다") {
            MistakePuzzleRules.grade(listOf(line("e2e4", 400)), "a2a3", moverIsWhite = true).shouldBeNull()
        }
    }
})
