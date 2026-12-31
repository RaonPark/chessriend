package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.user.application.AuthProperties
import org.raonpark.chessriend.user.domain.AccessToken
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.RefreshToken
import org.springframework.http.ResponseCookie
import org.springframework.http.server.reactive.ServerHttpResponse
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * 로그인 쿠키를 쓰고 지운다. 스크립트가 읽지 못하게 둘 다 HttpOnly 다.
 * 지울 때도 쓸 때와 같은 Path 여야 브라우저가 지운다.
 */
@Component
class AuthCookies(properties: AuthProperties) {

    /** 웹 주소가 https 면 켠다. http 인 로컬에서 켜면 브라우저가 쿠키를 버린다 */
    val secure: Boolean = properties.webBaseUrl.scheme == "https"

    fun write(response: ServerHttpResponse, tokens: LoginTokens) {
        response.addCookie(cookie(ACCESS_TOKEN, ACCESS_PATH, tokens.accessToken.value, AccessToken.TTL))
        response.addCookie(cookie(REFRESH_TOKEN, REFRESH_PATH, tokens.refreshToken.value, RefreshToken.TTL))
    }

    fun clear(response: ServerHttpResponse) {
        response.addCookie(cookie(ACCESS_TOKEN, ACCESS_PATH, "", Duration.ZERO))
        response.addCookie(cookie(REFRESH_TOKEN, REFRESH_PATH, "", Duration.ZERO))
    }

    private fun cookie(name: String, path: String, value: String, maxAge: Duration): ResponseCookie =
        ResponseCookie.from(name, value)
            .path(path)
            .maxAge(maxAge)
            .httpOnly(true)
            .secure(secure)
            .sameSite("Lax")
            .build()

    companion object {
        const val ACCESS_TOKEN = "access_token"
        const val REFRESH_TOKEN = "refresh_token"

        /** API 문서(`/swagger-ui.html`, `/v3/api-docs`)도 로그인해야 열리므로 `/api` 로 좁히지 않는다 */
        private const val ACCESS_PATH = "/"

        /** 재발급·로그아웃과 구글에서 돌아오는 주소에만 보낸다 */
        private const val REFRESH_PATH = "/api/auth"
    }
}
