package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import java.net.URI

class AuthPropertiesTest : DescribeSpec({

    describe("webUrl") {
        it("웹 주소 끝의 / 가 있든 없든 같은 주소를 만든다") {
            val expected = URI.create("https://chessriend.example/login")
            AuthProperties(webBaseUrl = URI.create("https://chessriend.example")).webUrl("/login") shouldBe expected
            AuthProperties(webBaseUrl = URI.create("https://chessriend.example/")).webUrl("/login") shouldBe expected
        }

        it("http(s) 절대 주소가 아니면 시작하지 않는다") {
            shouldThrow<IllegalArgumentException> { AuthProperties(webBaseUrl = URI.create("chessriend.example")) }
            shouldThrow<IllegalArgumentException> { AuthProperties(webBaseUrl = URI.create("ftp://chessriend.example")) }
        }
    }

    describe("jwtSecret") {
        it("비어 있거나 32바이트 이상이어야 하고, 오류 문구에 값을 넣지 않는다") {
            AuthProperties(jwtSecret = "")
            AuthProperties(jwtSecret = "s".repeat(32))
            val error = shouldThrow<IllegalArgumentException> { AuthProperties(jwtSecret = "short-secret-value") }
            error.message!! shouldNotContain "short-secret-value"
        }
    }

    describe("google.configured") {
        it("ID와 시크릿이 모두 있어야 한다") {
            AuthProperties.Google("id", "secret").configured shouldBe true
            AuthProperties.Google("id", "").configured shouldBe false
            AuthProperties.Google("", "secret").configured shouldBe false
        }
    }
})
