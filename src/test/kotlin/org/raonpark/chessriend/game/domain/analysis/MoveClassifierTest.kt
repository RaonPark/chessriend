package org.raonpark.chessriend.game.domain.analysis

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.EvalScore

/**
 * 프론트 classification.test.ts 의 evalToCp/classifyMove/detectBrilliant 케이스를 1:1 포팅.
 */
class MoveClassifierTest : DescribeSpec({

    describe("evalToCp") {
        it("cp 값을 그대로 반환") {
            MoveClassifier.evalToCp(EvalScore(cp = 150, mate = null)) shouldBe 150
            MoveClassifier.evalToCp(EvalScore(cp = -200, mate = null)) shouldBe -200
            MoveClassifier.evalToCp(EvalScore(cp = 0, mate = null)) shouldBe 0
        }
        it("양수 mate-in-N → 높은 양수 cp") {
            MoveClassifier.evalToCp(EvalScore(cp = null, mate = 1)) shouldBe 9999
            MoveClassifier.evalToCp(EvalScore(cp = null, mate = 5)) shouldBe 9995
        }
        it("음수 mate-in-N → 높은 음수 cp") {
            MoveClassifier.evalToCp(EvalScore(cp = null, mate = -1)) shouldBe -9999
            MoveClassifier.evalToCp(EvalScore(cp = null, mate = -3)) shouldBe -9997
        }
        it("cp/mate 모두 null → 0") {
            MoveClassifier.evalToCp(EvalScore(cp = null, mate = null)) shouldBe 0
        }
    }

    describe("classifyMove") {
        it("30%p 이상 → blunder") {
            MoveClassifier.classifyMove(30.0) shouldBe "blunder"
            MoveClassifier.classifyMove(50.0) shouldBe "blunder"
        }
        it("20-30%p → mistake") {
            MoveClassifier.classifyMove(20.0) shouldBe "mistake"
            MoveClassifier.classifyMove(29.0) shouldBe "mistake"
        }
        it("10-20%p → inaccuracy") {
            MoveClassifier.classifyMove(10.0) shouldBe "inaccuracy"
            MoveClassifier.classifyMove(19.0) shouldBe "inaccuracy"
        }
        it("10%p 미만 → null") {
            MoveClassifier.classifyMove(0.0).shouldBeNull()
            MoveClassifier.classifyMove(9.0).shouldBeNull()
        }
    }

    describe("detectBrilliant") {
        it("포획 희생: 비싼 기물로 싼 기물 잡고 위험 위치 + winLoss 작음 → true") {
            MoveClassifier.detectBrilliant(0.0, PieceKind.BISHOP, PieceKind.PAWN, true, moverWinAfter = 60.0) shouldBe true
            MoveClassifier.detectBrilliant(1.0, PieceKind.QUEEN, PieceKind.PAWN, true, moverWinAfter = 60.0) shouldBe true
            MoveClassifier.detectBrilliant(1.0, PieceKind.ROOK, PieceKind.KNIGHT, true, moverWinAfter = 60.0) shouldBe true
        }
        it("비-포획 공짜 희생 → true") {
            MoveClassifier.detectBrilliant(0.0, PieceKind.QUEEN, null, true, moverWinAfter = 60.0) shouldBe true
            MoveClassifier.detectBrilliant(1.0, PieceKind.ROOK, null, true, moverWinAfter = 60.0) shouldBe true
        }
        it("isAtRisk=false → false") {
            MoveClassifier.detectBrilliant(0.0, PieceKind.QUEEN, PieceKind.PAWN, false, moverWinAfter = 60.0) shouldBe false
            MoveClassifier.detectBrilliant(0.0, PieceKind.QUEEN, null, false, moverWinAfter = 60.0) shouldBe false
            MoveClassifier.detectBrilliant(1.0, PieceKind.ROOK, PieceKind.KNIGHT, false, moverWinAfter = 60.0) shouldBe false
        }
        it("같은 가치/더 싼 기물로 포획 → false") {
            MoveClassifier.detectBrilliant(0.0, PieceKind.KNIGHT, PieceKind.BISHOP, true, moverWinAfter = 60.0) shouldBe false
            MoveClassifier.detectBrilliant(0.0, PieceKind.PAWN, PieceKind.QUEEN, true, moverWinAfter = 60.0) shouldBe false
        }
        it("winLoss tolerance(2) 이상 → false") {
            MoveClassifier.detectBrilliant(1.0, PieceKind.QUEEN, PieceKind.PAWN, true, moverWinAfter = 60.0) shouldBe true
            MoveClassifier.detectBrilliant(2.0, PieceKind.QUEEN, PieceKind.PAWN, true, moverWinAfter = 60.0) shouldBe false
            MoveClassifier.detectBrilliant(5.0, PieceKind.ROOK, null, true, moverWinAfter = 60.0) shouldBe false
        }
        it("수를 둔 뒤 이미 진 포지션(둔 쪽 승률 < 25%)이면 희생이어도 false") {
            // 진 포지션에서는 무엇을 둬도 승률이 0% 근처라 winLoss가 작게 나와 희생이 탁월수로 오인된다
            MoveClassifier.detectBrilliant(0.0, PieceKind.QUEEN, PieceKind.ROOK, true, moverWinAfter = 0.5) shouldBe false
            MoveClassifier.detectBrilliant(0.0, PieceKind.QUEEN, PieceKind.ROOK, true, moverWinAfter = 24.9) shouldBe false
            MoveClassifier.detectBrilliant(0.0, PieceKind.QUEEN, PieceKind.ROOK, true, moverWinAfter = 25.0) shouldBe true
        }
    }

    describe("isSacrifice") {
        it("순손실 2 이상이면 누가 잡든 희생") {
            MoveClassifier.isSacrifice(PieceKind.KNIGHT, netLoss = 2, firstCapturer = PieceKind.PAWN) shouldBe true
            MoveClassifier.isSacrifice(PieceKind.KNIGHT, netLoss = 3, firstCapturer = PieceKind.KNIGHT) shouldBe true
            MoveClassifier.isSacrifice(PieceKind.ROOK, netLoss = 2, firstCapturer = PieceKind.BISHOP) shouldBe true
        }
        it("순손실 1이라도 더 싼 기물에게 잡히면 기물 희생 (나이트를 주고 폰 두 개, 룩을 주고 마이너+폰)") {
            MoveClassifier.isSacrifice(PieceKind.KNIGHT, netLoss = 1, firstCapturer = PieceKind.PAWN) shouldBe true
            MoveClassifier.isSacrifice(PieceKind.BISHOP, netLoss = 1, firstCapturer = PieceKind.KING) shouldBe true
            MoveClassifier.isSacrifice(PieceKind.ROOK, netLoss = 1, firstCapturer = PieceKind.KNIGHT) shouldBe true
            MoveClassifier.isSacrifice(PieceKind.QUEEN, netLoss = 1, firstCapturer = PieceKind.ROOK) shouldBe true
        }
        it("순손실 1인데 같은 값 기물에게 잡히면 교환 뒤 폰을 잃은 것이라 희생 아님") {
            MoveClassifier.isSacrifice(PieceKind.KNIGHT, netLoss = 1, firstCapturer = PieceKind.KNIGHT) shouldBe false
            MoveClassifier.isSacrifice(PieceKind.KNIGHT, netLoss = 1, firstCapturer = PieceKind.BISHOP) shouldBe false
            MoveClassifier.isSacrifice(PieceKind.ROOK, netLoss = 1, firstCapturer = PieceKind.ROOK) shouldBe false
        }
        it("폰은 킹에게만 잡혀도 희생 아님 (폰 희생·갬빗 제외)") {
            MoveClassifier.isSacrifice(PieceKind.PAWN, netLoss = 1, firstCapturer = PieceKind.KING) shouldBe false
            MoveClassifier.isSacrifice(PieceKind.PAWN, netLoss = 1, firstCapturer = PieceKind.PAWN) shouldBe false
        }
        it("순손실 0 이하이거나 잡는 기물이 없으면 희생 아님") {
            MoveClassifier.isSacrifice(PieceKind.KNIGHT, netLoss = 0, firstCapturer = PieceKind.PAWN) shouldBe false
            MoveClassifier.isSacrifice(PieceKind.QUEEN, netLoss = -3, firstCapturer = null) shouldBe false
            MoveClassifier.isSacrifice(PieceKind.KNIGHT, netLoss = 1, firstCapturer = null) shouldBe false
        }
    }
})
