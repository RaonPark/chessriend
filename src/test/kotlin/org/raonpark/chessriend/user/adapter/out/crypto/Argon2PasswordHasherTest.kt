package org.raonpark.chessriend.user.adapter.out.crypto

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldStartWith
import org.raonpark.chessriend.user.domain.Password

class Argon2PasswordHasherTest : DescribeSpec({
    val hasher = Argon2PasswordHasher()

    describe("Argon2PasswordHasher") {
        it("OWASP 최소 설정으로 계산하고, 결과가 password_hash 칸(100자)에 들어간다") {
            val hash = hasher.hash(Password("12345678"))
            hash shouldStartWith "\$argon2id\$v=19\$m=19456,t=2,p=1\$"
            hash.length shouldBeLessThanOrEqual 100
        }

        it("같은 비밀번호도 해시는 매번 다르고, 둘 다 맞는다") {
            val password = Password.choose("가나다 pass 1!")
            val (first, second) = List(2) { hasher.hash(password) }
            first shouldNotBe second
            listOf(first, second).forEach { hasher.matches(password, it) shouldBe true }
            hasher.matches(Password("가나다 pass 1"), first) shouldBe false
        }

        it("허용하는 가장 긴 비밀번호도 끝까지 비교한다") {
            val hash = hasher.hash(Password.choose("a".repeat(Password.MAX_LENGTH)))
            hasher.matches(Password("a".repeat(Password.MAX_LENGTH)), hash) shouldBe true
            hasher.matches(Password("a".repeat(Password.MAX_LENGTH - 1) + "b"), hash) shouldBe false
        }

        it("로그인 칸에 아주 긴 값을 넣거나 저장된 값을 읽을 수 없어도 오류 없이 false") {
            hasher.matches(Password("b".repeat(5_000)), hasher.hash(Password("12345678"))) shouldBe false
            hasher.matches(Password("12345678"), "\$2a\$10\$not-an-argon2-hash") shouldBe false
        }

        it("비밀번호가 없는 계정은 무엇을 넣어도 false") {
            listOf("decoy", "", "12345678").forEach { hasher.matches(Password(it), null) shouldBe false }
        }
    }
})
