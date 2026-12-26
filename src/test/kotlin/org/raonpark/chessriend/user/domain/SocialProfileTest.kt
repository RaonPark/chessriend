package org.raonpark.chessriend.user.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class SocialProfileTest : DescribeSpec({

    fun profile(email: String = "alice@example.com", name: String? = "Alice", id: String = "sub-1") =
        SocialProfile(AuthProvider.GOOGLE, id, email, emailVerified = true, emailOwnerGuaranteed = true, name = name)

    describe("normalizedEmail") {
        it("앞뒤 공백을 떼고 소문자로 바꾼다") {
            profile(email = " Alice@Example.COM ").normalizedEmail shouldBe "alice@example.com"
        }
    }

    describe("initialNickname") {
        it("이름이 있으면 이름을 쓴다") {
            profile(name = " 앨리스 ").initialNickname shouldBe "앨리스"
        }

        it("이름이 없거나 공백이면 이메일 앞부분을 쓴다") {
            profile(name = null).initialNickname shouldBe "alice"
            profile(name = "   ").initialNickname shouldBe "alice"
        }

        it("닉네임 한도(50자)에서 자른다") {
            profile(name = "가".repeat(50)).initialNickname shouldBe "가".repeat(50)
            profile(name = "가".repeat(51)).initialNickname shouldBe "가".repeat(50)
        }
    }

    describe("잘못된 값") {
        it("ID나 이메일이 비면 만들 수 없다") {
            shouldThrow<IllegalArgumentException> { profile(id = " ") }
            shouldThrow<IllegalArgumentException> { profile(email = "") }
        }

        it("이메일이 254자를 넘으면 만들 수 없다") {
            profile(email = "a".repeat(242) + "@example.com").email.length shouldBe 254
            shouldThrow<IllegalArgumentException> { profile(email = "a".repeat(243) + "@example.com") }
        }
    }
})
