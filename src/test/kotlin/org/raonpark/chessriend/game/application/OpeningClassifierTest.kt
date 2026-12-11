package org.raonpark.chessriend.game.application

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.adapter.out.chess.ChesslibAdapter
import org.raonpark.chessriend.game.adapter.out.chess.LichessOpeningBook
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Move
import org.raonpark.chessriend.game.domain.Opening

/** 실제 chesslib + 리체스 표로 판정 — 내 DB의 chess.com 게임 이름과 같은 수순을 쓴다 */
class OpeningClassifierTest : DescribeSpec({

    val classifier = OpeningClassifier(ChesslibAdapter(), LichessOpeningBook())

    // 가져온 게임처럼 FEN 은 비워 둔다 — SAN 재생으로 판정해야 한다
    fun moves(vararg sans: String): List<Move> = sans.mapIndexed { i, san ->
        Move(number = i / 2 + 1, color = if (i % 2 == 0) Color.WHITE else Color.BLACK, san = san, fen = "", timeSpent = null, comment = null)
    }

    val chessComName = Opening(eco = null, name = "Giuoco Piano Game Giuoco Pianissimo Variation 4...Nf6")

    describe("classify") {
        it("chess.com 이름(구분자 없음)을 표 이름으로 바꾼다 — 가장 깊게 맞는 라인") {
            // 1.e4 e5 2.Nf3 Nc6 3.Bc4 Bc5 4.d3 Nf6 5.h3 h6 — 4...Nf6 의 포지션은 표의 3...Nf6 4.d3 Bc5 와 같다(트랜스포지션).
            // 5.h3 부터는 표에 없으므로 그 포지션이 가장 깊다
            val result = classifier.classify(
                moves("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "d3", "Nf6", "h3", "h6"),
                fallback = chessComName,
            )
            result shouldBe Opening(eco = "C50", name = "Italian Game: Giuoco Pianissimo, Normal")
            result?.family shouldBe "Italian Game"
            result?.variation shouldBe "Giuoco Pianissimo"
        }

        it("표를 벗어난 뒤의 수는 무시하고 마지막으로 맞은 포지션을 쓴다") {
            val result = classifier.classify(moves("e4", "e5", "Nf3", "Nc6", "Bc4", "a5", "a4", "Ra6"), fallback = null)
            result?.name shouldBe "Italian Game"
        }

        it("리체스가 준 이름과 같은 결과 — Evans Gambit") {
            val result = classifier.classify(
                moves("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "b4", "Bxb4", "c3", "Ba5", "d4", "exd4", "O-O", "dxc3"),
                fallback = Opening(eco = "C52", name = "Italian Game: Evans Gambit"),
            )
            result?.family shouldBe "Italian Game"
            result?.variation shouldBe "Evans Gambit"
        }

        it("수순이 달라도 같은 포지션이면 같은 이름 (트랜스포지션)") {
            // 표: 1.e4 e5 2.Nf3 Nc6 3.Bc4 Bc5 4.c3 Nf6 5.d3 — 4.d3 Nf6 5.c3 순서로 둬도 같은 포지션
            val result = classifier.classify(moves("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "d3", "Nf6", "c3"), fallback = null)
            result?.name shouldBe "Italian Game: Classical Variation, Giuoco Pianissimo"
            result?.variation shouldBe "Classical Variation"
        }

        it("수가 없으면 원래 오프닝을 둔다") {
            classifier.classify(emptyList(), fallback = chessComName) shouldBe chessComName
        }

        it("수순을 재생하지 못하면(잘못된 SAN) 원래 오프닝을 둔다") {
            classifier.classify(moves("Ke9"), fallback = chessComName) shouldBe chessComName
        }
    }
})
