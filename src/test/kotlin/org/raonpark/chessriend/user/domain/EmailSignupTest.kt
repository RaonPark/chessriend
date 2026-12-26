package org.raonpark.chessriend.user.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.string.shouldNotContain
import java.time.Instant

class EmailSignupTest : DescribeSpec({

    describe("SignupCode") {
        it("항상 6자리 숫자를 만든다 (앞의 0도 남긴다)") {
            repeat(1_000) { SignupCode.generate().value shouldMatch "[0-9]{6}" }
        }

        it("6자리 숫자가 아니면 만들지 못한다") {
            listOf("", "12345", "1234567", "12a456", " 12345", "１２３４５６").forEach {
                shouldThrow<IllegalArgumentException> { SignupCode(it) }
            }
        }

        it("코드가 같아도 가입이 다르면 해시가 다르다") {
            val code = SignupCode("418203")
            code.hash(SignupId("a")) shouldNotBe code.hash(SignupId("b"))
        }
    }

    describe("EmailSignup") {
        val id = SignupId.generate()
        val signup = EmailSignup(id.hash(), "alice@example.com", "hash", SignupCode("418203").hash(id), Instant.EPOCH)

        it("그 가입의 코드만 맞는다") {
            signup.matches(SignupCode("418203"), id) shouldBe true
            signup.matches(SignupCode("418204"), id) shouldBe false
            signup.matches(SignupCode("418203"), SignupId.generate()) shouldBe false
        }
    }

    describe("원문 감추기") {
        it("문자열로 바꿔도 값이 나오지 않는다") {
            val id = SignupId.generate()
            val token = PasswordResetToken.generate()
            id.toString() shouldNotContain id.value
            token.toString() shouldNotContain token.value
            SignupCode("418203").toString() shouldNotContain "418203"
        }
    }
})
