package org.raonpark.chessriend.user.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

class EmailLoginTest : DescribeSpec({

    describe("EmailAddress") {
        it("앞뒤 공백을 떼고 소문자로 맞춘다") {
            EmailAddress.parse("  Alice.B+chess@Example.CO.KR ").value shouldBe "alice.b+chess@example.co.kr"
        }

        listOf(
            "", "alice", "alice@", "@example.com", "alice@example", "a b@example.com", "alice@exam ple.com",
            "alice@example.com, bob@example.com", "alice@example.com\nBcc: bob@example.com", "앨리스@example.com",
            // 메일 라이브러리가 받지 않는 점
            ".alice@example.com", "alice.@example.com", "alice..b@example.com",
        ).forEach { raw ->
            it("받지 않는다: ${raw.replace("\n", "\\n")}") {
                shouldThrow<IllegalArgumentException> { EmailAddress.parse(raw) }
            }
        }

        it("254자까지 받는다") {
            val domain = "@example.com"
            EmailAddress.parse("a".repeat(254 - domain.length) + domain).value.length shouldBe 254
            shouldThrow<IllegalArgumentException> { EmailAddress.parse("a".repeat(255 - domain.length) + domain) }
        }
    }

    describe("Password") {
        it("새 비밀번호는 8자 이상 128자 이하") {
            Password.choose("12345678").value shouldBe "12345678"
            Password.choose("a".repeat(128)).value.length shouldBe 128
            Password.choose("가".repeat(128)).value.length shouldBe 128
            listOf("", "1234567", "a".repeat(129), "가".repeat(129)).forEach {
                shouldThrow<IllegalArgumentException> { Password.choose(it) }
            }
        }

        it("공백도 비밀번호의 일부라 다듬지 않는다") {
            Password.choose(" pass word ").value shouldBe " pass word "
        }

        it("문자열로 바꿔도, 규칙에 어긋난 값의 오류에도 원문이 나오지 않는다") {
            Password("secret-1").toString() shouldNotContain "secret"
            shouldThrow<IllegalArgumentException> { Password.choose("secret") }.message!! shouldNotContain "secret"
        }
    }
})
