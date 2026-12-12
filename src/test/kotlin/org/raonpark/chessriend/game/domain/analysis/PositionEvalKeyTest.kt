package org.raonpark.chessriend.game.domain.analysis

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class PositionEvalKeyTest : DescribeSpec({

    describe("PositionEvalKey.from") {
        it("halfmove clock 과 fullmove number 를 제거해 트랜스포지션이 같은 키가 된다") {
            val k1 = PositionEvalKey.from(
                fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
                depth = 18,
                multiPv = 2,
            )
            val k2 = PositionEvalKey.from(
                fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 4 12",
                depth = 18,
                multiPv = 2,
            )

            k1 shouldBe k2
            k1.fenKey shouldBe "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3"
        }

        it("차례나 캐슬링 권한, depth, multiPv 가 다르면 다른 키가 된다") {
            val base = PositionEvalKey.from("8/8/8/8/8/8/8/4K2k w - - 0 1", depth = 18, multiPv = 2)
            val otherTurn = PositionEvalKey.from("8/8/8/8/8/8/8/4K2k b - - 0 1", depth = 18, multiPv = 2)
            val otherDepth = PositionEvalKey.from("8/8/8/8/8/8/8/4K2k w - - 0 1", depth = 12, multiPv = 2)
            val otherMultiPv = PositionEvalKey.from("8/8/8/8/8/8/8/4K2k w - - 0 1", depth = 18, multiPv = 1)

            base shouldNotBe otherTurn
            base shouldNotBe otherDepth
            base shouldNotBe otherMultiPv
        }

        it("빈 FEN 이나 0 이하 depth/multiPv 는 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> { PositionEvalKey.from("   ", 18, 2) }
            shouldThrow<IllegalArgumentException> { PositionEvalKey.from("8/8/8/8/8/8/8/4K2k w - -", 0, 2) }
            shouldThrow<IllegalArgumentException> { PositionEvalKey.from("8/8/8/8/8/8/8/4K2k w - -", 18, 0) }
        }
    }
})
