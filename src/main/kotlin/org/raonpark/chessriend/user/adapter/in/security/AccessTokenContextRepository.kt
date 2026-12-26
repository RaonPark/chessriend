package org.raonpark.chessriend.user.adapter.`in`.security

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.reactor.mono
import org.raonpark.chessriend.user.adapter.`in`.web.AuthCookies
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContext
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import org.springframework.security.web.server.context.ServerSecurityContextRepository
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange

private val log = KotlinLogging.logger {}

/**
 * 요청의 액세스 토큰 쿠키로 로그인 상태를 정한다. 서버에는 아무것도 저장하지 않는다.
 *
 * `oauth2ResourceServer()` 를 쓰지 않는 이유는 두 가지다.
 * - 토큰이 있는 요청의 CSRF 검사를 자동으로 끈다. 헤더로 보내는 토큰에는 맞지만 쿠키는 브라우저가 알아서 붙인다
 * - 잘못된 토큰이면 공개 경로도 401 로 끊는다. 서버를 다시 띄워 서명이 바뀌면 재발급(`/api/auth/refresh`)까지 막힌다
 *
 * 그래서 잘못된 토큰은 로그인하지 않은 것으로 보고, 막을지는 경로 규칙이 정한다.
 */
@Component
class AccessTokenContextRepository(
    private val decoder: ReactiveJwtDecoder,
) : ServerSecurityContextRepository {

    override fun load(exchange: ServerWebExchange) = mono { readContext(exchange) }.cache()

    override fun save(exchange: ServerWebExchange, context: SecurityContext?) = mono<Void> { null }

    private suspend fun readContext(exchange: ServerWebExchange): SecurityContext? {
        val token = exchange.request.cookies.getFirst(AuthCookies.ACCESS_TOKEN)?.value
        if (token.isNullOrBlank()) return null
        val jwt = try {
            decoder.decode(token).awaitSingleOrNull()
        } catch (e: JwtException) {
            log.debug { "Ignoring invalid access token: ${e.message}" }
            null
        }
        val userId = jwt?.subject ?: return null
        return SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(userId, null, emptyList()))
    }
}
