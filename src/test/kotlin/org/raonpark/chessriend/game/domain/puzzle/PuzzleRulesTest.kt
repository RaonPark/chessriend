package org.raonpark.chessriend.game.domain.puzzle

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.PositionEval

class PuzzleRulesTest : DescribeSpec({

    // 백 관점 cp → Win%: 0=50, +100≈59.1, +300≈75.1, -100≈40.9, +600≈90.1, +800≈95.0
    fun cp(v: Int) = EvalScore(cp = v, mate = null)
    fun mate(n: Int) = EvalScore(cp = null, mate = n)
    fun eval(best: EvalScore, second: EvalScore?, bestMove: String? = "e2e4") =
        PositionEval(best = best, secondBest = second, bestMove = bestMove)

    describe("isOpportunity") {
        it("상대의 mistake·blunder 만 전술 기회") {
            PuzzleRules.isOpportunity("mistake") shouldBe true
            PuzzleRules.isOpportunity("blunder") shouldBe true
        }

        it("inaccuracy·특수 분류·분류 없음은 전술 기회가 아니다") {
            PuzzleRules.isOpportunity("inaccuracy") shouldBe false
            PuzzleRules.isOpportunity("brilliant") shouldBe false
            PuzzleRules.isOpportunity("only") shouldBe false
            PuzzleRules.isOpportunity(null) shouldBe false
        }
    }

    describe("isFoundInGame") {
        it("실수 계열이 아닌 내 수는 정답을 찾은 것") {
            PuzzleRules.isFoundInGame(null) shouldBe true
            PuzzleRules.isFoundInGame("only") shouldBe true
            PuzzleRules.isFoundInGame("brilliant") shouldBe true
        }

        it("inaccuracy·mistake·blunder 면 놓친 것") {
            PuzzleRules.isFoundInGame("inaccuracy") shouldBe false
            PuzzleRules.isFoundInGame("mistake") shouldBe false
            PuzzleRules.isFoundInGame("blunder") shouldBe false
        }
    }

    describe("moverWin") {
        it("백 차례면 백 관점 승률, 흑 차례면 뒤집은 승률") {
            PuzzleRules.moverWin(cp(300), moverIsWhite = true) shouldBe (75.1 plusOrMinus 0.1)
            PuzzleRules.moverWin(cp(300), moverIsWhite = false) shouldBe (24.9 plusOrMinus 0.1)
        }
    }

    describe("isUniqueBest") {
        it("2순위가 20%p 이상 나쁘면 유일수") {
            // 75.1 vs 50.0 → 25.1%p
            PuzzleRules.isUniqueBest(eval(cp(300), cp(0)), moverIsWhite = true) shouldBe true
        }

        it("2순위도 비슷하게 좋으면(여러 수가 우세 유지) 유일수가 아니다") {
            // 75.1 vs 59.1 → 16%p
            PuzzleRules.isUniqueBest(eval(cp(300), cp(100)), moverIsWhite = true) shouldBe false
            // 이미 크게 이기는 중: 95.0 vs 90.1
            PuzzleRules.isUniqueBest(eval(cp(800), cp(600)), moverIsWhite = true) shouldBe false
        }

        it("흑 차례면 흑 관점으로 비교한다") {
            // 백 관점 -300(흑 75.1) vs 0(흑 50.0)
            PuzzleRules.isUniqueBest(eval(cp(-300), cp(0)), moverIsWhite = false) shouldBe true
            PuzzleRules.isUniqueBest(eval(cp(-300), cp(-100)), moverIsWhite = false) shouldBe false
        }

        it("2순위가 없으면(합법 수 하나) 강제 수라 유일") {
            PuzzleRules.isUniqueBest(eval(cp(0), null), moverIsWhite = true) shouldBe true
        }
    }

    describe("isMateInOne") {
        it("차례인 쪽의 1수 메이트만 인정한다") {
            PuzzleRules.isMateInOne(eval(mate(1), mate(1)), moverIsWhite = true) shouldBe true
            PuzzleRules.isMateInOne(eval(mate(-1), mate(-1)), moverIsWhite = false) shouldBe true
            PuzzleRules.isMateInOne(eval(mate(2), cp(0)), moverIsWhite = true) shouldBe false
            PuzzleRules.isMateInOne(eval(mate(1), cp(0)), moverIsWhite = false) shouldBe false
        }
    }

    describe("canStart") {
        it("유일수이고 내가 유리해지면 퍼즐을 시작할 수 있다") {
            // 75.1 vs 50.0
            PuzzleRules.canStart(eval(cp(300), cp(0)), moverIsWhite = true) shouldBe true
            PuzzleRules.canStart(eval(cp(-300), cp(0)), moverIsWhite = false) shouldBe true
        }

        it("첫 수가 유일수가 아니면 퍼즐이 아니다") {
            PuzzleRules.canStart(eval(cp(300), cp(100)), moverIsWhite = true) shouldBe false
        }

        it("최선수를 둬도 유리하지 않으면(70% 미만) 전술 퍼즐이 아니다") {
            // 59.1 vs 18.6 → 유일수지만 +1 정도라 '전술로 이기는' 장면이 아님
            PuzzleRules.canStart(eval(cp(100), cp(-400)), moverIsWhite = true) shouldBe false
        }

        it("1수 메이트는 메이트 수가 여러 개여도 퍼즐이 된다") {
            PuzzleRules.canStart(eval(mate(1), mate(1)), moverIsWhite = true) shouldBe true
            PuzzleRules.canStart(eval(mate(-1), mate(-1)), moverIsWhite = false) shouldBe true
        }

        it("최선수를 모르거나 합법 수가 하나뿐이면 시작할 수 없다") {
            PuzzleRules.canStart(eval(cp(300), cp(0), bestMove = null), moverIsWhite = true) shouldBe false
            PuzzleRules.canStart(eval(cp(300), null), moverIsWhite = true) shouldBe false
        }
    }

    describe("canContinue") {
        it("내 차례가 유일수면 이어간다") {
            PuzzleRules.canContinue(eval(cp(300), cp(0)), moverIsWhite = true) shouldBe true
        }

        it("여러 수가 우세를 유지하면 이어가지 않는다(직전 내 수에서 성공 종료)") {
            PuzzleRules.canContinue(eval(cp(800), cp(600)), moverIsWhite = true) shouldBe false
        }

        it("1수 메이트면 메이트 수가 여러 개여도 이어간다") {
            PuzzleRules.canContinue(eval(mate(1), mate(1)), moverIsWhite = true) shouldBe true
        }

        it("강제 수(합법 수 하나)도 이어간다") {
            PuzzleRules.canContinue(eval(cp(300), null), moverIsWhite = true) shouldBe true
        }

        it("최선수를 모르면 멈춘다") {
            PuzzleRules.canContinue(eval(cp(300), cp(0), bestMove = null), moverIsWhite = true) shouldBe false
        }
    }

    describe("isZugzwang") {
        // 상대 = 흑. 평가는 모두 백 관점
        it("상대가 차례를 넘길 수 있다면 승률이 15%p 이상 좋아지면 추크츠방") {
            // 둬야 하면 +600(흑 9.9%) / 넘기면 +100(흑 40.9%)
            PuzzleRules.isZugzwang(eval(cp(600), null), eval(cp(100), null), opponentIsWhite = false) shouldBe true
        }

        it("차이가 15%p 미만이면 아니다") {
            // +300(흑 24.9%) vs +200(흑 32.4%) → 7.5%p
            PuzzleRules.isZugzwang(eval(cp(300), null), eval(cp(200), null), opponentIsWhite = false) shouldBe false
        }

        it("상대가 백이면 백 관점 승률로 비교한다") {
            // 둬야 하면 -600(백 9.9%) / 넘기면 0(백 50%)
            PuzzleRules.isZugzwang(eval(cp(-600), null), eval(cp(0), null), opponentIsWhite = true) shouldBe true
        }

        it("둘 다 메이트당하는 중이면 넘겨도 나아지지 않는다") {
            PuzzleRules.isZugzwang(eval(mate(3), null), eval(mate(2), null), opponentIsWhite = false) shouldBe false
        }
    }
})

