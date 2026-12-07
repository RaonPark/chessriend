package org.raonpark.chessriend.game.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.UUID

class VisitorIdTest : DescribeSpec({

    describe("parse") {
        it("표준 UUID 를 받는다 (앞뒤 공백·대문자 허용)") {
            VisitorId.parse(" 3F2A8A3C-6A8E-4C43-9A0D-6F1D2A4B5C6D ").value shouldBe
                UUID.fromString("3f2a8a3c-6a8e-4c43-9a0d-6f1d2a4b5c6d")
        }

        it("UUID 형식이 아니면 IllegalArgumentException") {
            listOf("", "abc", "1-1-1-1-1", "3f2a8a3c6a8e4c439a0d6f1d2a4b5c6d").forEach { raw ->
                shouldThrow<IllegalArgumentException> { VisitorId.parse(raw) }
            }
        }
    }
})
