package org.raonpark.chessriend.user.adapter.`in`.security

import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.reactor.mono
import org.raonpark.chessriend.user.adapter.`in`.web.AuthCookies
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity
import org.springframework.security.config.web.server.SecurityWebFiltersOrder
import org.springframework.security.config.web.server.ServerHttpSecurity
import org.springframework.security.config.web.server.invoke
import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository
import org.springframework.security.oauth2.client.web.server.DefaultServerOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.server.ServerOAuth2AuthorizedClientRepository
import org.springframework.security.web.server.SecurityWebFilterChain
import org.springframework.security.web.server.csrf.CookieServerCsrfTokenRepository
import org.springframework.security.web.server.csrf.CsrfToken
import org.springframework.security.web.server.csrf.ServerCsrfTokenRequestAttributeHandler
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache
import org.springframework.security.web.server.util.matcher.PathPatternParserServerWebExchangeMatcher
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import reactor.core.publisher.Mono

/**
 * 모든 API 의 접근 규칙. 공개 경로만 적고 나머지는 전부 로그인이 필요하다 — 새 API 를 만들면 자동으로 막힌다.
 *
 * 로그인 상태는 쿠키의 액세스 토큰으로만 판단한다([AccessTokenContextRepository]).
 * 쿠키는 브라우저가 알아서 붙이므로 GET 이 아닌 요청은 CSRF 토큰을 확인한다.
 */
@Configuration
@EnableWebFluxSecurity
class SecurityConfig(
    private val accessTokens: AccessTokenContextRepository,
    private val errors: SecurityErrorResponder,
    private val socialLogin: SocialLoginHandler,
    private val clientRegistrations: ReactiveClientRegistrationRepository,
    private val cookies: AuthCookies,
) {

    @Bean
    fun securityWebFilterChain(http: ServerHttpSecurity): SecurityWebFilterChain = http {
        securityContextRepository = accessTokens
        authorizeExchange {
            PUBLIC_PATHS.forEach { authorize(it, permitAll) }
            authorize(anyExchange, authenticated)
        }
        csrf {
            csrfTokenRepository = csrfCookies()
            // 기본 핸들러는 토큰을 요청마다 가려서(XOR) 쿠키 값을 그대로 보내는 프론트와 맞지 않는다
            csrfTokenRequestHandler = ServerCsrfTokenRequestAttributeHandler()
            accessDeniedHandler = errors.accessDeniedHandler
        }
        exceptionHandling {
            authenticationEntryPoint = errors.entryPoint
            accessDeniedHandler = errors.accessDeniedHandler
        }
        oauth2Login {
            clientRegistrationRepository = clientRegistrations
            authorizationRequestResolver = DefaultServerOAuth2AuthorizationRequestResolver(
                clientRegistrations,
                PathPatternParserServerWebExchangeMatcher(GoogleClientConfig.AUTHORIZATION_PATTERN),
            )
            authenticationMatcher = PathPatternParserServerWebExchangeMatcher(GoogleClientConfig.CALLBACK_PATTERN)
            authorizedClientRepository = NoStoreAuthorizedClientRepository
            authenticationSuccessHandler = socialLogin.onSuccess
            authenticationFailureHandler = socialLogin.onFailure
        }
        requestCache { requestCache = NoOpServerRequestCache.getInstance() }
        httpBasic { disable() }
        formLogin { disable() }
        logout { disable() }
        addFilterAfter(issueCsrfCookie, SecurityWebFiltersOrder.CSRF)
        addFilterBefore(socialLogin.unexpectedErrorFilter, SecurityWebFiltersOrder.HTTP_BASIC)
    }

    private fun csrfCookies() = CookieServerCsrfTokenRepository.withHttpOnlyFalse().apply {
        setCookiePath("/")
        setCookieCustomizer { it.secure(cookies.secure).sameSite("Lax") }
    }

    /** 토큰은 누가 읽어야 만들어진다. 미리 읽어 두어 첫 응답에 `XSRF-TOKEN` 쿠키가 실리게 한다 */
    private val issueCsrfCookie = WebFilter { exchange, chain ->
        mono<Void> { exchange.getAttribute<Mono<CsrfToken>>(CsrfToken::class.java.name)?.awaitSingleOrNull(); null }
            .then(chain.filter(exchange))
    }

    /** 구글 액세스 토큰은 로그인 확인에만 쓰고 버린다. 기본값은 사용자마다 메모리에 쌓아 둔다 */
    private object NoStoreAuthorizedClientRepository : ServerOAuth2AuthorizedClientRepository {
        override fun <T : OAuth2AuthorizedClient> loadAuthorizedClient(
            clientRegistrationId: String,
            principal: Authentication?,
            exchange: ServerWebExchange,
        ) = mono<T> { null }

        override fun saveAuthorizedClient(
            authorizedClient: OAuth2AuthorizedClient,
            principal: Authentication?,
            exchange: ServerWebExchange,
        ) = mono<Void> { null }

        override fun removeAuthorizedClient(
            clientRegistrationId: String,
            principal: Authentication?,
            exchange: ServerWebExchange,
        ) = mono<Void> { null }
    }

    companion object {
        private val PUBLIC_PATHS = listOf(
            "/api/auth/**",
            "/api/patch-notes/**",
            "/actuator/health",
            "/actuator/prometheus", // Prometheus 가 로그인 없이 수집한다
        )
    }
}
