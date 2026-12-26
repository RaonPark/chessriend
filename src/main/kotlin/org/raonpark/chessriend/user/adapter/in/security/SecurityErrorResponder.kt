package org.raonpark.chessriend.user.adapter.`in`.security

import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.reactor.mono
import org.raonpark.chessriend.shared.exception.ErrorResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.server.reactive.ServerHttpResponse
import org.springframework.security.web.server.ServerAuthenticationEntryPoint
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler
import org.springframework.stereotype.Component
import reactor.core.publisher.Mono
import tools.jackson.databind.ObjectMapper

/** 보안 필터가 막은 요청에도 컨트롤러와 같은 모양([ErrorResponse])으로 답한다 */
@Component
class SecurityErrorResponder(
    private val objectMapper: ObjectMapper,
) {
    /** 로그인하지 않음 → 401 */
    val entryPoint = ServerAuthenticationEntryPoint { exchange, _ ->
        mono<Void> { write(exchange.response, HttpStatus.UNAUTHORIZED, "Login required") }
    }

    /** CSRF 토큰이 없거나 틀림 → 403 */
    val accessDeniedHandler = ServerAccessDeniedHandler { exchange, _ ->
        mono<Void> { write(exchange.response, HttpStatus.FORBIDDEN, "CSRF token is missing or invalid") }
    }

    private suspend fun write(response: ServerHttpResponse, status: HttpStatus, message: String): Nothing? {
        response.statusCode = status
        response.headers.contentType = MediaType.APPLICATION_JSON
        val body = objectMapper.writeValueAsBytes(ErrorResponse(status.value(), status.reasonPhrase, message))
        response.writeWith(Mono.just(response.bufferFactory().wrap(body))).awaitSingleOrNull()
        return null
    }
}
