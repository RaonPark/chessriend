package org.raonpark.chessriend.game.domain.puzzle

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.PositionEval

class PuzzleRulesTest : DescribeSpec({

    // 백 관점 cp → Win%: -300=24.9, -223=30.6, -100=40.9, 0=50, +100=59.1, +150=63.5, +200=67.6, +243=71.0,
    // +300=75.1, +388=80.7, +400=81.4, +450=84.0, +500=86.3, +600=90.1
    fun cp(v: Int) = EvalScore(cp = v, mate = null)
    fun mate(n: Int) = EvalScore(cp = null, mate = n)
    fun eval(best: EvalScore, second: EvalScore?, bestMove: String? = "e2e4") =
        PositionEval(best = best, secondBest = second, bestMove = bestMove)
    fun step(move: String, forced: Boolean = false) = SolutionStep(move, forced)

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

    describe("startKind") {
        it("상대 수로 내 승률이 30%p 넘게 오르고 +4 이상이면 우세 퍼즐") {
            // 50.0 → 84.0
            PuzzleRules.startKind(cp(0), cp(450), moverIsWhite = true, materialDiff = 0) shouldBe PuzzleKind.ADVANTAGE
            // 경계: 정확히 +4 는 "+4 미만"이 아니다 (50.0 → 81.4)
            PuzzleRules.startKind(cp(0), cp(400), moverIsWhite = true, materialDiff = 0) shouldBe PuzzleKind.ADVANTAGE
        }

        it("승률이 30%p 넘게 오르지 않았으면 퍼즐 후보가 아니다") {
            // 59.1 → 84.0 = 24.9%p
            PuzzleRules.startKind(cp(100), cp(450), moverIsWhite = true, materialDiff = -3) shouldBe null
        }

        it("+2 미만이면 승률이 크게 올라도 후보가 아니다") {
            // 24.9 → 63.5 = 38.6%p 지만 +1.5
            PuzzleRules.startKind(cp(-300), cp(150), moverIsWhite = true, materialDiff = -3) shouldBe null
        }

        it("+2 이상 +4 미만이면 내가 기물로 뒤진 장면만 (vs trikss: −2.23 → +3.88, 기물 −3)") {
            PuzzleRules.startKind(cp(-223), cp(388), moverIsWhite = true, materialDiff = -3) shouldBe PuzzleKind.ADVANTAGE
            PuzzleRules.startKind(cp(-223), cp(388), moverIsWhite = true, materialDiff = 0) shouldBe null
            // 경계: 정확히 +2, 기물 −1
            PuzzleRules.startKind(cp(-300), cp(200), moverIsWhite = true, materialDiff = -1) shouldBe PuzzleKind.ADVANTAGE
        }

        it("이미 기물로 앞서 있으면 메이트라도 후보가 아니다") {
            PuzzleRules.startKind(cp(0), cp(450), moverIsWhite = true, materialDiff = 1) shouldBe null
            PuzzleRules.startKind(cp(0), mate(3), moverIsWhite = true, materialDiff = 1) shouldBe null
        }

        it("14수 안 메이트면 메이트 퍼즐 — 1수 메이트도 (수준 구분을 옮기지 않아서)") {
            PuzzleRules.startKind(cp(0), mate(1), moverIsWhite = true, materialDiff = 0) shouldBe PuzzleKind.MATE
            PuzzleRules.startKind(cp(0), mate(14), moverIsWhite = true, materialDiff = 0) shouldBe PuzzleKind.MATE
        }

        it("15수 이상 메이트는 우세 퍼즐 조건으로 본다 (리체스 mate_soon 경계)") {
            PuzzleRules.startKind(cp(0), mate(15), moverIsWhite = true, materialDiff = 0) shouldBe PuzzleKind.ADVANTAGE
            PuzzleRules.startKind(cp(0), mate(16), moverIsWhite = true, materialDiff = 0) shouldBe PuzzleKind.ADVANTAGE
        }

        it("상대 수 전에 이미 +3 넘게 이기고 있었으면 15수 안 메이트일 때만") {
            PuzzleRules.startKind(cp(350), mate(3), moverIsWhite = true, materialDiff = 0) shouldBe PuzzleKind.MATE
            PuzzleRules.startKind(cp(350), mate(16), moverIsWhite = true, materialDiff = 0) shouldBe null
            PuzzleRules.startKind(mate(5), cp(900), moverIsWhite = true, materialDiff = 0) shouldBe null
        }

        it("흑 차례면 흑 관점으로 본다") {
            PuzzleRules.startKind(cp(0), cp(-450), moverIsWhite = false, materialDiff = 0) shouldBe PuzzleKind.ADVANTAGE
            PuzzleRules.startKind(cp(0), mate(-2), moverIsWhite = false, materialDiff = 0) shouldBe PuzzleKind.MATE
            // 백이 메이트시키는 장면은 흑에게 기회가 아니다
            PuzzleRules.startKind(cp(0), mate(2), moverIsWhite = false, materialDiff = 0) shouldBe null
        }
    }

    describe("isValidAttack") {
        it("1·2순위 승률 차가 35%p를 넘으면 유일수") {
            // 86.3 vs 50.0 → 36.3%p
            PuzzleRules.isValidAttack(eval(cp(500), cp(0)), moverIsWhite = true) shouldBe true
            PuzzleRules.isValidAttack(eval(mate(2), cp(0)), moverIsWhite = true) shouldBe true
        }

        it("35%p 이하면 유일수가 아니다 (vs trikss: +2.43 vs 0.00 = 21%p)") {
            PuzzleRules.isValidAttack(eval(cp(243), cp(0)), moverIsWhite = true) shouldBe false
            // 81.4 vs 50.0 → 31.4%p
            PuzzleRules.isValidAttack(eval(cp(400), cp(0)), moverIsWhite = true) shouldBe false
            // 메이트 경로가 여럿이면(2수·3수 메이트) 어느 쪽이든 이긴다
            PuzzleRules.isValidAttack(eval(mate(2), mate(3)), moverIsWhite = true) shouldBe false
        }

        it("흑 차례면 흑 관점으로 비교한다") {
            PuzzleRules.isValidAttack(eval(cp(-500), cp(0)), moverIsWhite = false) shouldBe true
            PuzzleRules.isValidAttack(eval(cp(-400), cp(0)), moverIsWhite = false) shouldBe false
        }

        it("2순위가 없으면(합법 수 하나) 강제 수라 유일") {
            PuzzleRules.isValidAttack(eval(cp(0), null), moverIsWhite = true) shouldBe true
        }

        it("1수 메이트는 메이트가 아닌 최선수가 80% 이하일 때만 유일") {
            PuzzleRules.isValidAttack(eval(mate(1), cp(300)), moverIsWhite = true) shouldBe true
            PuzzleRules.isValidAttack(eval(mate(1), cp(400)), moverIsWhite = true) shouldBe false
            PuzzleRules.isValidAttack(eval(mate(-1), cp(-300)), moverIsWhite = false) shouldBe true
            // 1수 메이트 vs 2수 메이트
            PuzzleRules.isValidAttack(eval(mate(1), mate(2)), moverIsWhite = true) shouldBe false
        }

        it("1수 메이트가 여러 개면 따로 평가한 메이트가 아닌 최선수로 판단한다") {
            PuzzleRules.isValidAttack(eval(mate(1), mate(1)), moverIsWhite = true, bestNonMating = cp(300)) shouldBe true
            PuzzleRules.isValidAttack(eval(mate(1), mate(1)), moverIsWhite = true, bestNonMating = cp(600)) shouldBe false
            // 메이트가 아닌 수가 없다(모든 수가 메이트)
            PuzzleRules.isValidAttack(eval(mate(1), mate(1)), moverIsWhite = true, bestNonMating = null) shouldBe true
        }
    }

    describe("hasSeveralMatesInOne") {
        it("1·2순위가 모두 차례인 쪽의 1수 메이트일 때만") {
            PuzzleRules.hasSeveralMatesInOne(eval(mate(1), mate(1)), moverIsWhite = true) shouldBe true
            PuzzleRules.hasSeveralMatesInOne(eval(mate(-1), mate(-1)), moverIsWhite = false) shouldBe true
            PuzzleRules.hasSeveralMatesInOne(eval(mate(1), cp(0)), moverIsWhite = true) shouldBe false
            PuzzleRules.hasSeveralMatesInOne(eval(mate(1), null), moverIsWhite = true) shouldBe false
            PuzzleRules.hasSeveralMatesInOne(eval(mate(1), mate(1)), moverIsWhite = false) shouldBe false
        }
    }

    describe("keepsAdvantage") {
        it("내 평가가 +2 이상이거나 내가 메이트시키면 이어 간다") {
            PuzzleRules.keepsAdvantage(cp(200), moverIsWhite = true) shouldBe true
            PuzzleRules.keepsAdvantage(cp(199), moverIsWhite = true) shouldBe false
            PuzzleRules.keepsAdvantage(mate(5), moverIsWhite = true) shouldBe true
            PuzzleRules.keepsAdvantage(mate(-3), moverIsWhite = true) shouldBe false
            PuzzleRules.keepsAdvantage(cp(-250), moverIsWhite = false) shouldBe true
        }
    }

    describe("keepsMate") {
        it("15수 안에 내가 메이트시킬 때만 이어 간다") {
            PuzzleRules.keepsMate(mate(15), moverIsWhite = true) shouldBe true
            PuzzleRules.keepsMate(mate(16), moverIsWhite = true) shouldBe false
            PuzzleRules.keepsMate(cp(2000), moverIsWhite = true) shouldBe false
            PuzzleRules.keepsMate(mate(-2), moverIsWhite = true) shouldBe false
            PuzzleRules.keepsMate(mate(-3), moverIsWhite = false) shouldBe true
        }
    }

    describe("finishAdvantageLine") {
        it("내 수로 끝나면 그대로") {
            PuzzleRules.finishAdvantageLine(listOf(step("m1"), step("r1"), step("m2"))) shouldBe listOf("m1", "r1", "m2")
        }

        it("상대 수로 끝나면 잘라낸다") {
            PuzzleRules.finishAdvantageLine(listOf(step("m1"), step("r1"), step("m2"), step("r2"))) shouldBe
                listOf("m1", "r1", "m2")
        }

        it("마지막 내 수가 강제 수면 그 앞 내 수까지 잘라낸다") {
            PuzzleRules.finishAdvantageLine(
                listOf(step("m1"), step("r1"), step("m2"), step("r2"), step("m3", forced = true), step("r3")),
            ) shouldBe listOf("m1", "r1", "m2")
            // 첫 수가 강제 수인 것은 상관없다(마지막 내 수만 본다)
            PuzzleRules.finishAdvantageLine(listOf(step("m1", forced = true), step("r1"), step("m2"))) shouldBe
                listOf("m1", "r1", "m2")
        }

        it("내 수 하나만 남으면 퍼즐이 아니다") {
            PuzzleRules.finishAdvantageLine(emptyList()) shouldBe null
            PuzzleRules.finishAdvantageLine(listOf(step("m1"))) shouldBe null
            PuzzleRules.finishAdvantageLine(listOf(step("m1"), step("r1"))) shouldBe null
            PuzzleRules.finishAdvantageLine(listOf(step("m1"), step("r1"), step("m2", forced = true))) shouldBe null
        }
    }

    describe("repeatedPositions") {
        // 1.Nf3 Nf6 2.Ng1 Ng8 3.Nf3 Nf6 — 3.Nf3 뒤 장면이 1.Nf3 뒤 장면과 같다
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val shuffle = listOf(
            start,
            "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1",
            "rnbqkb1r/pppppppp/5n2/8/8/5N2/PPPPPPPP/RNBQKB1R w KQkq - 2 2",
            "rnbqkb1r/pppppppp/5n2/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 3 2",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 4 3",
            "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 5 3",
            "rnbqkb1r/pppppppp/5n2/8/8/5N2/PPPPPPPP/RNBQKB1R w KQkq - 6 4",
        )

        it("되풀이된 장면부터 폰 수(되돌릴 수 없는 수)가 나오기 전까지 뺀다") {
            val fens = shuffle + listOf(
                "rnbqkb1r/pppppppp/5n2/8/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq e3 0 4",
                "rnbqkbnr/pppppppp/8/8/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 1 5",
            )
            // 4번(시작 장면으로 돌아옴)은 리체스처럼 세지 않는다. 7번(4.e4)부터 다시 본다
            PuzzleRules.repeatedPositions(fens) shouldBe setOf(5, 6)
        }

        it("캐슬링 권한이 바뀌는 수도 되돌릴 수 없는 수로 본다") {
            // 4.Rg1 — 50수 카운터는 그대로지만 백 킹사이드 캐슬링 권한이 사라진다
            val fens = shuffle + "rnbqkb1r/pppppppp/5n2/8/8/5N2/PPPPPPPP/RNBQKBR1 b Qkq - 7 4"
            PuzzleRules.repeatedPositions(fens) shouldBe setOf(5, 6)
        }

        it("되풀이가 없으면 빼는 장면이 없다") {
            PuzzleRules.repeatedPositions(shuffle.take(4)).shouldBeEmpty()
            PuzzleRules.repeatedPositions(emptyList()).shouldBeEmpty()
        }
    }

    describe("isRepetition") {
        val afterNf3 = "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 1 1"

        it("수 번호·50수 카운터만 다른 같은 장면이면 되풀이") {
            PuzzleRules.isRepetition(listOf(afterNf3), "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 5 3") shouldBe true
        }

        it("차례가 다르면 다른 장면") {
            PuzzleRules.isRepetition(listOf(afterNf3), "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R w KQkq - 5 3") shouldBe false
            PuzzleRules.isRepetition(emptyList(), afterNf3) shouldBe false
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
