package org.raonpark.chessriend.game.domain

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ImportStatusTest : DescribeSpec({

    fun status(remaining: Duration) = ImportStatus(latestGameAt = null, cooldownRemaining = remaining)

    describe("cooldownRemainingSeconds") {
        it("남은 시간을 초로 올려 센다 — 조금이라도 남으면 1초") {
            status(200.milliseconds).cooldownRemainingSeconds shouldBe 1L
            status(60.seconds).cooldownRemainingSeconds shouldBe 60L
            status(60_001.milliseconds).cooldownRemainingSeconds shouldBe 61L
        }

        it("쿨다운이 없으면 0초이고 쿨다운 중이 아니다") {
            status(Duration.ZERO).cooldownRemainingSeconds shouldBe 0L
            status(Duration.ZERO).isCoolingDown shouldBe false
            status((-5).seconds).cooldownRemainingSeconds shouldBe 0L
        }
    }
})
