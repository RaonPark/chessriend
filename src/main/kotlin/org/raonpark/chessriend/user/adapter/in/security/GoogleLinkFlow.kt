package org.raonpark.chessriend.user.adapter.`in`.security

import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.raonpark.chessriend.user.domain.PasswordProof
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository
import org.springframework.security.oauth2.client.web.server.DefaultServerOAuth2AuthorizationRequestResolver
import org.springframework.security.oauth2.client.web.server.WebSessionOAuth2ServerAuthorizationRequestRepository
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import java.net.URI

/**
 * 로그인한 사용자가 구글 계정을 이으려고 구글에 다녀오는 길. 돌아오는 주소는 로그인과 같다([SocialLoginHandler]).
 *
 * 누구의 연결인지를 구글에 보내는 `state` 와 함께 세션에 적는다. 연결을 그만두고 같은 브라우저에서
 * 다른 사람이 구글로 로그인하면 `state` 가 달라져, 앞 사람의 계정에 이어지지 않는다.
 */
@Component
class GoogleLinkFlow(clientRegistrations: ReactiveClientRegistrationRepository) {

    /** 구글에 계정이 하나만 로그인되어 있으면 묻지 않고 그 계정으로 돌아오므로, 이을 계정을 고르게 한다 */
    private val authorizationRequests = DefaultServerOAuth2AuthorizationRequestResolver(clientRegistrations).apply {
        setAuthorizationRequestCustomizer { request ->
            request.additionalParameters { it["prompt"] = "select_account" }
        }
    }

    /** `oauth2Login` 이 콜백에서 읽는 기본 저장소와 같은 자리(세션)에 쓴다 */
    private val requestRepository = WebSessionOAuth2ServerAuthorizationRequestRepository()

    /** @return 브라우저가 이동할 구글 주소 */
    suspend fun start(exchange: ServerWebExchange, proof: PasswordProof): URI {
        val request = authorizationRequests.resolve(exchange, GoogleClientConfig.REGISTRATION_ID).awaitSingle()
        requestRepository.saveAuthorizationRequest(request, exchange).awaitSingleOrNull()
        exchange.session.awaitSingle().attributes[SESSION_KEY] = Pending(requireNotNull(request.state), proof)
        return URI.create(request.authorizationRequestUri)
    }

    /** 이 콜백이 [start] 로 떠난 것이면 그때 확인한 증표. 로그인하러 다녀온 것이면 null */
    suspend fun find(exchange: ServerWebExchange): PasswordProof? {
        val pending = exchange.session.awaitSingle().attributes[SESSION_KEY] as? Pending ?: return null
        return pending.proof.takeIf { pending.state == exchange.request.queryParams.getFirst("state") }
    }

    private data class Pending(val state: String, val proof: PasswordProof)

    companion object {
        private const val SESSION_KEY = "google-link"
    }
}
