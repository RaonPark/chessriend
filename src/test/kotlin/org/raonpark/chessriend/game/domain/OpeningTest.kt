package org.raonpark.chessriend.game.domain

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class OpeningTest : DescribeSpec({

    describe("family / variation") {
        it("\"패밀리: 변화, 하위\" → 패밀리와 첫 변화만") {
            val opening = Opening(eco = "C55", name = "Italian Game: Two Knights Defense, Modern Bishop's Opening")
            opening.family shouldBe "Italian Game"
            opening.variation shouldBe "Two Knights Defense"
        }

        it("변화만 있는 이름") {
            val opening = Opening(eco = "E76", name = "King's Indian Defense: Four Pawns Attack")
            opening.family shouldBe "King's Indian Defense"
            opening.variation shouldBe "Four Pawns Attack"
        }

        it("패밀리 이름만 있으면 변화는 null") {
            val opening = Opening(eco = "C50", name = "Italian Game")
            opening.family shouldBe "Italian Game"
            opening.variation.shouldBeNull()
        }

        it("표로 판정하지 못한 옛 이름(구분자 없음)은 이름 전체가 패밀리") {
            val opening = Opening(eco = null, name = "Giuoco Piano Game Giuoco Pianissimo Variation 4...Nf6")
            opening.family shouldBe "Giuoco Piano Game Giuoco Pianissimo Variation 4...Nf6"
            opening.variation.shouldBeNull()
        }
    }
})
