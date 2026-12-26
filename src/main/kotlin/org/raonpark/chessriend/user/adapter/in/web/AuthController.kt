package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.shared.exception.UnauthorizedException
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.port.`in`.ManageLoginSessionUseCase
import org.springframework.http.HttpStatus
import org.springframework.http.server.reactive.ServerHttpResponse
import org.springframework.web.bind.annotation.CookieValue
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** 로그인 유지와 로그아웃. 구글 로그인 시작·콜백은 `SecurityConfig` 의 필터가 처리한다 */
@RestController
@RequestMapping("/api/auth")
class AuthController(
    private val loginSessions: ManageLoginSessionUseCase,
    private val cookies: AuthCookies,
) {

    @PostMapping("/refresh")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun refresh(
        @CookieValue(AuthCookies.REFRESH_TOKEN, required = false) refreshToken: String?,
        response: ServerHttpResponse,
    ) {
        val tokens = refreshToken?.let { loginSessions.refresh(RefreshToken(it)) }
        if (tokens == null) {
            cookies.clear(response)
            throw UnauthorizedException("Login session is missing or expired")
        }
        cookies.write(response, tokens)
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun logout(
        @CookieValue(AuthCookies.REFRESH_TOKEN, required = false) refreshToken: String?,
        response: ServerHttpResponse,
    ) {
        refreshToken?.let { loginSessions.logout(RefreshToken(it)) }
        cookies.clear(response)
    }
}
