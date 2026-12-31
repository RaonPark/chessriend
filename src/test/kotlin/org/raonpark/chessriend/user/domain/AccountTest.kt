package org.raonpark.chessriend.user.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

class AccountTest : DescribeSpec({

    describe("Nickname") {
        it("앞뒤 공백을 떼고, 가운데 공백과 이모지는 그대로 둔다") {
            Nickname.parse("  라온 😀 Park ").value shouldBe "라온 😀 Park"
        }

        it("50자까지 받는다") {
            Nickname.parse(" " + "가".repeat(50)).value.length shouldBe 50
        }

        listOf("빈 값" to "", "공백" to " \t ", "51자" to "가".repeat(51), "줄바꿈" to "a\nb", "NUL" to "a\u0000b").forEach { (name, raw) ->
            it("$name 은 받지 않는다") {
                shouldThrow<IllegalArgumentException> { Nickname.parse(raw) }
            }
        }
    }

    describe("PasswordProof") {
        it("toString 에 비밀번호 해시가 나오지 않는다") {
            PasswordProof(7L, "secret-hash").toString() shouldNotContain "secret-hash"
        }
    }
})
