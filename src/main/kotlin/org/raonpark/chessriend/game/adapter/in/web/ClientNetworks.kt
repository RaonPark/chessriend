package org.raonpark.chessriend.game.adapter.`in`.web

import org.raonpark.chessriend.game.domain.analysis.ClientNetwork
import org.springframework.http.server.reactive.ServerHttpRequest
import java.net.InetAddress

/**
 * 요청을 보낸 네트워크. 프록시 뒤에서는 `server.forward-headers-strategy` 를 켜야 프록시가 아닌 사용자 주소가 나온다.
 *
 * `X-Forwarded-For` 에서 온 값은 아무 문자열이나 될 수 있어, 도메인 조회(DNS)를 하지 않는 [InetAddress.ofLiteral] 로만 읽는다.
 */
internal fun ServerHttpRequest.clientNetwork(): ClientNetwork {
    val remote = remoteAddress ?: return ClientNetwork.UNKNOWN
    remote.address?.let { return ClientNetwork.of(it) }
    return try {
        ClientNetwork.of(InetAddress.ofLiteral(remote.hostString))
    } catch (_: IllegalArgumentException) {
        ClientNetwork.UNKNOWN
    }
}
