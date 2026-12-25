package org.raonpark.chessriend.game.adapter.`in`.web

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.raonpark.chessriend.game.domain.analysis.ClientNetwork
import org.springframework.http.server.reactive.ServerHttpRequest
import java.net.InetAddress
import java.net.InetSocketAddress

class ClientNetworksTest : DescribeSpec({

    fun networkOf(remote: InetSocketAddress?) =
        mockk<ServerHttpRequest> { every { remoteAddress } returns remote }.clientNetwork()

    describe("clientNetwork") {
        it("연결한 주소를 쓴다") {
            networkOf(InetSocketAddress(InetAddress.ofLiteral("203.0.113.1"), 50000)) shouldBe ClientNetwork("203.0.113.1")
        }

        it("프록시 헤더에서 온 주소(해석 전)도 읽는다") {
            networkOf(InetSocketAddress.createUnresolved("203.0.113.7", 0)) shouldBe ClientNetwork("203.0.113.7")
        }

        it("주소가 아닌 문자열이나 빈 주소는 모르는 네트워크 하나로 묶는다") {
            networkOf(InetSocketAddress.createUnresolved("example.com", 0)) shouldBe ClientNetwork.UNKNOWN
            networkOf(null) shouldBe ClientNetwork.UNKNOWN
        }
    }
})
