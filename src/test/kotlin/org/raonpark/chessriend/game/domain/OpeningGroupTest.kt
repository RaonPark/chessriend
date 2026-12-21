package org.raonpark.chessriend.game.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class OpeningGroupTest : DescribeSpec({

    describe("OpeningFamilyCount.groupOf") {
        it("이름별 게임 수를 패밀리 → 변화로 묶고, 하위 변화는 변화에 합친다") {
            val groups = OpeningFamilyCount.groupOf(
                listOf(
                    OpeningCount("Italian Game: Two Knights Defense", 3),
                    OpeningCount("Italian Game: Two Knights Defense, Modern Bishop's Opening", 4),
                    OpeningCount("Italian Game: Giuoco Pianissimo", 4),
                    OpeningCount("Italian Game", 1),
                    OpeningCount("King's Indian Defense: Four Pawns Attack", 2),
                ),
            )

            groups shouldBe listOf(
                OpeningFamilyCount(
                    family = "Italian Game",
                    count = 12,
                    variations = listOf(
                        OpeningVariationCount("Two Knights Defense", 7),
                        OpeningVariationCount("Giuoco Pianissimo", 4),
                        OpeningVariationCount(null, 1),
                    ),
                ),
                OpeningFamilyCount("King's Indian Defense", 2, listOf(OpeningVariationCount("Four Pawns Attack", 2))),
            )
        }

        it("패밀리·변화 모두 게임 많은 순, 같으면 이름 순. 기본형은 게임이 많아도 맨 끝") {
            val groups = OpeningFamilyCount.groupOf(
                listOf(
                    OpeningCount("Sicilian Defense", 5),
                    OpeningCount("Sicilian Defense: Open", 1),
                    OpeningCount("Sicilian Defense: Alapin Variation", 1),
                    OpeningCount("French Defense", 2),
                    OpeningCount("Caro-Kann Defense", 2),
                ),
            )

            groups.map { it.family } shouldBe listOf("Sicilian Defense", "Caro-Kann Defense", "French Defense")
            groups.first().variations shouldBe listOf(
                OpeningVariationCount("Alapin Variation", 1),
                OpeningVariationCount("Open", 1),
                OpeningVariationCount(null, 5),
            )
        }

        it("게임이 없으면 빈 목록") {
            OpeningFamilyCount.groupOf(emptyList()) shouldBe emptyList()
        }
    }

    describe("OpeningFilter.of") {
        it("패밀리만 → 패밀리 전체") {
            OpeningFilter.of("Italian Game", null, base = false) shouldBe OpeningFilter.Family("Italian Game")
        }

        it("패밀리 + 변화 → 한 변화") {
            OpeningFilter.of("Italian Game", "Two Knights Defense", base = false) shouldBe
                OpeningFilter.Variation("Italian Game", "Two Knights Defense")
        }

        it("패밀리 + 기본형 → 변화 이름 없는 게임") {
            OpeningFilter.of("Italian Game", null, base = true) shouldBe OpeningFilter.Base("Italian Game")
        }

        it("아무것도 없거나 빈 문자열이면 조건 없음") {
            OpeningFilter.of(null, null, base = false).shouldBeNull()
            OpeningFilter.of("  ", "", base = false).shouldBeNull()
        }

        it("패밀리 없이 변화/기본형만 오면 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> { OpeningFilter.of(null, "Two Knights Defense", base = false) }
            shouldThrow<IllegalArgumentException> { OpeningFilter.of(null, null, base = true) }
        }

        it("변화와 기본형을 함께 고르면 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> { OpeningFilter.of("Italian Game", "Two Knights Defense", base = true) }
        }
    }

    describe("OpeningFilter.lineName — 오프닝 표에서 대표 라인을 찾을 이름") {
        it("패밀리 전체와 기본형은 패밀리 이름") {
            OpeningFilter.Family("Italian Game").lineName shouldBe "Italian Game"
            OpeningFilter.Base("Italian Game").lineName shouldBe "Italian Game"
        }

        it("변화는 \"패밀리: 변화\"") {
            OpeningFilter.Variation("Italian Game", "Two Knights Defense").lineName shouldBe "Italian Game: Two Knights Defense"
        }
    }

    describe("OpeningSummary.of") {
        val filter = OpeningFilter.Family("Italian Game")
        val record = OutcomeCounts(wins = 1, draws = 0, losses = 1)

        it("cp loss 평균은 게임별 값의 평균을 반올림한 것이고, 분석 수는 평균에 든 게임 수") {
            val summary = OpeningSummary.of(filter, line = null, record = record, ownerAcpls = listOf(20, 31))

            summary.analyzedCount shouldBe 2
            summary.avgAcpl shouldBe 26 // 25.5 → 26
        }

        it("분석한 게임이 없으면 평균은 null") {
            val summary = OpeningSummary.of(filter, line = null, record = record, ownerAcpls = emptyList())

            summary.analyzedCount shouldBe 0
            summary.avgAcpl.shouldBeNull()
        }
    }
})
