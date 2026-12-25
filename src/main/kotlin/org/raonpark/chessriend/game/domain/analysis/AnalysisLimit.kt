package org.raonpark.chessriend.game.domain.analysis

import org.raonpark.chessriend.game.domain.VisitorId
import java.net.Inet6Address
import java.net.InetAddress

/** 지금 게임 분석을 시작할 수 없는 이유. 프론트 `AnalysisBlockReason` 과 짝이다 */
enum class AnalysisBlockReason {
    /** 이미 시작한 분석이 끝나지 않았다 */
    CONCURRENT_LIMIT,
}

/** 분석을 요청한 쪽. 방문자 ID 는 쉽게 새로 만들 수 있어 [network] 로도 함께 센다 */
data class AnalysisRequester(
    val visitorId: VisitorId,
    val network: ClientNetwork,
)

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

/**
 * 지금 분석을 시작할 수 있는지.
 *
 * @property blockedBy 막힌 이유. 시작할 수 있으면 null
 */
data class AnalysisAvailability(
    val blockedBy: AnalysisBlockReason?,
)
