package org.raonpark.chessriend.user.domain

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.string.shouldNotContain

class LoginTokensTest : DescribeSpec({

    describe("RefreshToken") {
        it("만들 때마다 다른 256비트 값이고 쿠키에 그대로 넣을 수 있다") {
            val token = RefreshToken.generate()
            token.value shouldMatch Regex("[A-Za-z0-9_-]{43}")
            token shouldNotBe RefreshToken.generate()
        }

        it("해시는 같은 값이면 같고 64자 16진수다") {
            RefreshToken("abc").hash() shouldBe "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            RefreshToken("abd").hash() shouldNotBe RefreshToken("abc").hash()
        }
    }

    it("로그에 찍혀도 토큰 값이 나오지 않는다") {
        LoginTokens(AccessToken("access-secret"), RefreshToken("refresh-secret")).toString() shouldNotContain "secret"
    }
})
