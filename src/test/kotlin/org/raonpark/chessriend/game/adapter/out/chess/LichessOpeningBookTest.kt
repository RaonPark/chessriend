package org.raonpark.chessriend.game.adapter.out.chess

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.Opening

/** 실제 리체스 표(resources/openings/{a..e}.tsv)로 포지션 → 오프닝 조회를 확인 */
class LichessOpeningBookTest : DescribeSpec({

    val book = LichessOpeningBook()
    val chess = ChesslibAdapter()

    fun fenAfter(vararg sans: String): String = chess.reconstructFens(sans.toList()).last()

    describe("표 읽기") {
        it("다섯 파일의 라인이 모두 포지션으로 들어간다") {
            // 2026-11 기준 3,865 라인. 같은 포지션을 가리키는 라인이 일부 있어 포지션 수는 조금 적다
            book.size shouldBeGreaterThan 3_500
        }
    }

    describe("lookup") {
        it("라인의 끝 포지션이면 그 이름과 ECO") {
            book.lookup(fenAfter("e4", "e5", "Nf3", "Nc6", "Bc4")) shouldBe Opening(eco = "C50", name = "Italian Game")
        }

        it("수순이 달라도 같은 포지션이면 같은 이름 (트랜스포지션)") {
            // 표: 1.e4 e5 2.Nf3 Nc6 3.Bc4 Nf6 4.Nc3 / 3.Nc3 Nf6 4.Bc4 순서로 둬도 같은 포지션
            val viaItalian = book.lookup(fenAfter("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Nc3"))
            val viaFourKnights = book.lookup(fenAfter("e4", "e5", "Nf3", "Nc6", "Nc3", "Nf6", "Bc4"))
            viaItalian?.name shouldBe "Four Knights Game: Italian Variation"
            viaFourKnights shouldBe viaItalian
        }

        it("앙파상 칸·수 카운터가 달라도 같은 포지션으로 본다") {
            // 1.e4 직후: chesslib 은 e3 을 앙파상 칸으로 적을 수 있다 — 표기와 무관하게 맞아야 한다
            book.lookup("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1")?.name shouldBe "King's Pawn Game"
            book.lookup("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1")?.name shouldBe "King's Pawn Game"
        }

        it("표에 없는 포지션 → null") {
            book.lookup(fenAfter("e4", "e5", "Ke2", "Ke7", "Ke3", "Ke6")).shouldBeNull()
        }

        it("시작 포지션은 이름이 없다") {
            book.lookup("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1").shouldBeNull()
        }
    }

    describe("lineOf") {
        it("이름이 정확히 같은 라인의 수순과 그 수순을 둔 뒤의 장면") {
            val line = book.lineOf("Italian Game")

            line?.moves shouldBe listOf("e4", "e5", "Nf3", "Nc6", "Bc4")
            line?.let { book.lookup(it.fen) }?.name shouldBe "Italian Game"
        }

        it("같은 이름의 라인이 여럿이면 수순이 가장 짧은 것 (Sicilian Defense: 1.e4 c5)") {
            book.lineOf("Sicilian Defense")?.moves shouldBe listOf("e4", "c5")
        }

        it("변화는 \"패밀리: 변화\" 이름으로 찾는다") {
            book.lineOf("Italian Game: Two Knights Defense")?.moves shouldBe listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6")
        }

        it("표에 없는 이름 → null") {
            book.lineOf("Italian Game: No Such Variation").shouldBeNull()
            book.lineOf("italian game").shouldBeNull()
        }
    }
})
