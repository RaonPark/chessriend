package org.raonpark.chessriend.shared.domain

import java.net.Inet6Address
import java.net.InetAddress

/**
 * 한 사용자로 볼 네트워크. IPv4 는 주소 그대로, IPv6 는 앞 64비트로 묶는다
 * (한 사용자가 /64 안에서 주소를 거의 무한히 바꿀 수 있다).
 */
@JvmInline
value class ClientNetwork(val value: String) {
    companion object {
        /** 주소를 알 수 없는 요청은 모두 한 네트워크로 센다 */
        val UNKNOWN = ClientNetwork("unknown")

        private const val IPV6_PREFIX_BYTES = 8

        fun of(address: InetAddress): ClientNetwork = when (address) {
            is Inet6Address -> ClientNetwork(
                address.address.take(IPV6_PREFIX_BYTES).joinToString("") { "%02x".format(it) } + "/64",
            )
            else -> ClientNetwork(address.hostAddress)
        }
    }
}
