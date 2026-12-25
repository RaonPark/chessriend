package org.raonpark.chessriend.game.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.analysis.AnalysisBlockReason
import org.raonpark.chessriend.game.domain.analysis.AnalysisRequester
import org.raonpark.chessriend.game.domain.analysis.ClientNetwork
import org.raonpark.chessriend.shared.exception.AnalysisLimitExceededException
import java.util.UUID

class AnalysisLimiterTest : DescribeSpec({

    fun requester(ip: String = "203.0.113.1") = AnalysisRequester(VisitorId(UUID.randomUUID()), ClientNetwork(ip))

    describe("동시 분석") {
        it("자리를 반납하기 전에는 막고, 반납하면 다시 시작할 수 있다") {
            val limiter = AnalysisLimiter(AnalysisLimitProperties())
            val visitor = requester()
            val permit = limiter.acquire(visitor)

            shouldThrow<AnalysisLimitExceededException> { limiter.acquire(visitor) }.retryAfterSeconds shouldBe 5
            limiter.availability(visitor).blockedBy shouldBe AnalysisBlockReason.CONCURRENT_LIMIT

            permit.releaseSlot()
            limiter.availability(visitor).blockedBy.shouldBeNull()
        }

        it("한 게임씩이면 몇 판이든 분석할 수 있다") {
            val limiter = AnalysisLimiter(AnalysisLimitProperties())
            val visitor = requester()

            repeat(1_000) { limiter.acquire(visitor).releaseSlot() }

            limiter.availability(visitor).blockedBy.shouldBeNull()
        }

        it("방문자 ID 를 새로 만들어도 같은 IP 면 IP 한도에 걸린다") {
            val limiter = AnalysisLimiter(AnalysisLimitProperties(ipConcurrent = 2))
            repeat(2) { limiter.acquire(requester()) }

            val fresh = requester()
            shouldThrow<AnalysisLimitExceededException> { limiter.acquire(fresh) }

            // 막힌 요청은 방문자 자리를 차지하지 않는다 — 다른 IP 로 옮기면 바로 시작할 수 있다
            limiter.availability(fresh.copy(network = ClientNetwork("203.0.113.9"))).blockedBy.shouldBeNull()
        }

        it("자리를 여러 번 반납해도 남의 자리를 비우지 않는다") {
            val limiter = AnalysisLimiter(AnalysisLimitProperties(ipConcurrent = 2))
            val finished = limiter.acquire(requester())
            limiter.acquire(requester())
            repeat(3) { finished.releaseSlot() }
            limiter.acquire(requester())

            limiter.availability(requester()).blockedBy shouldBe AnalysisBlockReason.CONCURRENT_LIMIT
        }
    }

    describe("설정") {
        it("0이면 그 한도를 끈다") {
            val limiter = AnalysisLimiter(AnalysisLimitProperties(visitorConcurrent = 0, ipConcurrent = 0))
            val visitor = requester()
            repeat(200) { limiter.acquire(visitor) }

            limiter.availability(visitor).blockedBy.shouldBeNull()
        }

        it("음수는 받지 않는다") {
            shouldThrow<IllegalArgumentException> { AnalysisLimitProperties(visitorConcurrent = -1) }
            shouldThrow<IllegalArgumentException> { AnalysisLimitProperties(ipConcurrent = -1) }
        }
    }
})
