package org.raonpark.chessriend.user.adapter.`in`.security

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import kotlinx.coroutines.reactor.mono
import org.raonpark.chessriend.shared.exception.EmailLoginRequiredException
import org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
import org.raonpark.chessriend.user.adapter.`in`.web.AuthCookies
import org.raonpark.chessriend.user.application.AuthProperties
import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.SocialProfile
import org.raonpark.chessriend.user.port.`in`.LoginWithSocialUseCase
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.security.web.server.DefaultServerRedirectStrategy
import org.springframework.security.web.server.authentication.ServerAuthenticationFailureHandler
import org.springframework.security.web.server.authentication.ServerAuthenticationSuccessHandler
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter

private val log = KotlinLogging.logger {}

/** 구글에서 돌아온 콜백의 마무리 — 성공하면 쿠키를 굽고 `/` 로, 실패하면 로그인 페이지로 보낸다 */
@Component
class SocialLoginHandler(
    private val loginWithSocial: LoginWithSocialUseCase,
    private val cookies: AuthCookies,
    private val properties: AuthProperties,
) {
    private val redirects = DefaultServerRedirectStrategy()

    val onSuccess = ServerAuthenticationSuccessHandler { webFilterExchange, authentication ->
        mono<Void> {
            val exchange = webFilterExchange.exchange
            val tokens = loginWithSocial.login(googleProfile(authentication.principal as OidcUser))
            cookies.write(exchange.response, tokens)
            finish(exchange, "/")
        }
    }

    /** 사용자가 동의를 취소했거나, state 가 맞지 않거나, 구글이 거절함 */
    val onFailure = ServerAuthenticationFailureHandler { webFilterExchange, exception ->
        mono<Void> {
            log.warn { "Google login failed: ${exception.message}" }
            finish(webFilterExchange.exchange, FAILURE_PATH)
        }
    }

    /**
     * 콜백은 브라우저가 직접 여는 주소라 JSON 오류를 보여 주면 안 된다.
     * [onFailure] 는 인증 예외만 받으므로 그 밖의 오류(가입 거절, 구글 통신 장애, DB 장애)를 여기서 받는다.
     */
    val unexpectedErrorFilter = WebFilter { exchange, chain ->
        val filtered = chain.filter(exchange)
        if (exchange.request.path.value() != GoogleClientConfig.CALLBACK_PATH) {
            filtered
        } else {
            filtered.onErrorResume { error ->
                mono<Void> {
                    if (error is SocialLoginRejectedException) log.warn { error.message }
                    else log.error(error) { "Google login callback failed" }
                    finish(exchange, if (error is EmailLoginRequiredException) REGISTERED_PATH else FAILURE_PATH)
                }
            }
        }
    }

    /** 구글에 다녀오는 동안만 쓰는 세션(state·nonce)을 지우고 웹으로 돌려보낸다 */
    private suspend fun finish(exchange: ServerWebExchange, path: String): Nothing? {
        exchange.session.awaitSingle().invalidate().awaitSingleOrNull()
        redirects.sendRedirect(exchange, properties.webUrl(path)).awaitSingleOrNull()
        return null
    }

    private fun googleProfile(user: OidcUser) = SocialProfile(
        provider = AuthProvider.GOOGLE,
        providerUserId = user.subject,
        email = user.email ?: throw SocialLoginRejectedException("email is missing"),
        emailVerified = user.emailVerified == true,
        emailOwnerGuaranteed = user.emailVerified == true && isHostedByGoogle(user),
        name = user.fullName,
    )

    /**
     * Gmail 이나 Workspace(`hd`) 주소인지. 구글은 이 둘만 지금 주인임을 보장한다.
     * https://developers.google.com/identity/gsi/web/guides/verify-google-id-token
     */
    private fun isHostedByGoogle(user: OidcUser): Boolean =
        user.email.endsWith("@gmail.com", ignoreCase = true) || !user.getClaimAsString("hd").isNullOrBlank()

    companion object {
        // 프론트 로그인 페이지가 `error` 를 읽어 문구를 보여 준다
        const val FAILURE_PATH = "/login?error=google"
        const val REGISTERED_PATH = "/login?error=registered"
    }
}
