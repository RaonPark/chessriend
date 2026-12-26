package org.raonpark.chessriend.support

import org.raonpark.chessriend.user.adapter.`in`.web.AuthCookies
import org.raonpark.chessriend.user.port.out.AccessTokenIssuer
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webtestclient.autoconfigure.WebTestClientBuilderCustomizer
import org.springframework.context.annotation.Bean

/**
 * 컨트롤러 테스트의 `WebTestClient` 를 로그인한 브라우저처럼 만든다 — 액세스 토큰 쿠키 + CSRF 쿠키·헤더.
 * 보안 필터를 끄지 않고 실제 토큰을 붙이므로, 테스트가 실제 요청과 같은 길을 지난다.
 *
 * 쓰는 법: `@Import(LoggedInWebTestClientConfig::class)`
 */
@TestConfiguration
class LoggedInWebTestClientConfig {

    @Bean
    fun loggedIn(accessTokens: AccessTokenIssuer) = WebTestClientBuilderCustomizer { builder ->
        builder
            .defaultCookie(AuthCookies.ACCESS_TOKEN, accessTokens.issue(USER_ID).value)
            .defaultCookie("XSRF-TOKEN", CSRF)
            .defaultHeader("X-XSRF-TOKEN", CSRF)
    }

    companion object {
        const val USER_ID = 1L
        private const val CSRF = "test-csrf-token"
    }
}
