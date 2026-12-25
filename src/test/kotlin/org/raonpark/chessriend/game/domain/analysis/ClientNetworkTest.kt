package org.raonpark.chessriend.game.domain.analysis

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.net.InetAddress

class ClientNetworkTest : DescribeSpec({

    fun network(address: String) = ClientNetwork.of(InetAddress.ofLiteral(address))

    describe("of") {
        it("IPv4 는 주소마다 따로 센다") {
            network("203.0.113.1").value shouldBe "203.0.113.1"
            network("203.0.113.1") shouldNotBe network("203.0.113.2")
        }

        it("IPv6 는 앞 64비트가 같으면 한 네트워크다") {
            network("2001:db8:1:2::1") shouldBe network("2001:db8:1:2:ffff:ffff:ffff:ffff")
            network("2001:db8:1:2::1") shouldNotBe network("2001:db8:1:3::1")
        }

        it("IPv4 를 IPv6 로 감싼 주소는 IPv4 로 센다") {
            network("::ffff:203.0.113.1") shouldBe network("203.0.113.1")
        }
    }
})
