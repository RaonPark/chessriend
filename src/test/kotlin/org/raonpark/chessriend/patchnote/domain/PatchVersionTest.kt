package org.raonpark.chessriend.patchnote.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe

class PatchVersionTest : DescribeSpec({

    describe("parse") {
        it("'1.2.1' → 자리별 숫자") {
            PatchVersion.parse("1.2.1") shouldBe PatchVersion(major = 1, minor = 2, patch = 1)
        }

        it("앞뒤 공백은 무시한다") {
            PatchVersion.parse(" 1.2.0 ") shouldBe PatchVersion(1, 2, 0)
        }

        it("toString 은 원래 모양으로 돌아간다") {
            PatchVersion.parse("10.0.3").toString() shouldBe "10.0.3"
        }

        listOf("1.2", "1.2.3.4", "abc", "v1.2.0", "1.-2.0", "", "1..0").forEach { bad ->
            it("형식이 아니면 IllegalArgumentException — '$bad'") {
                shouldThrow<IllegalArgumentException> { PatchVersion.parse(bad) }
            }
        }

        it("Int 범위를 넘는 숫자도 IllegalArgumentException (400으로 나가도록)") {
            shouldThrow<IllegalArgumentException> { PatchVersion.parse("1.99999999999.0") }
        }
    }

    describe("type") {
        it("x.0.0 은 대규모 업데이트") {
            PatchVersion(1, 0, 0).type shouldBe PatchType.MAJOR
        }

        it("x.y.0 은 업데이트") {
            PatchVersion(1, 2, 0).type shouldBe PatchType.MINOR
        }

        it("셋째 자리가 0이 아니면 패치 — 둘째 자리가 0이어도") {
            PatchVersion(1, 2, 1).type shouldBe PatchType.PATCH
            PatchVersion(2, 0, 1).type shouldBe PatchType.PATCH
        }
    }

    describe("비교") {
        it("자리마다 숫자로 비교한다 — 1.10.0 > 1.9.0") {
            PatchVersion.parse("1.10.0") shouldBeGreaterThan PatchVersion.parse("1.9.0")
        }

        it("앞자리가 먼저다 — 2.0.0 > 1.9.9") {
            PatchVersion.parse("2.0.0") shouldBeGreaterThan PatchVersion.parse("1.9.9")
        }

        it("셋째 자리까지 본다 — 1.2.1 > 1.2.0") {
            PatchVersion.parse("1.2.1") shouldBeGreaterThan PatchVersion.parse("1.2.0")
        }
    }
})
