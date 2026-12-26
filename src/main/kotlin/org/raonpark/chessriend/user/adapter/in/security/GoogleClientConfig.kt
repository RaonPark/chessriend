package org.raonpark.chessriend.user.adapter.`in`.security

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.user.application.AuthProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider
import org.springframework.security.oauth2.client.registration.InMemoryReactiveClientRegistrationRepository
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository

private val log = KotlinLogging.logger {}

@Configuration
class GoogleClientConfig(private val properties: AuthProperties) {

    /** 구글 키가 없어도 앱은 뜨게 자리표시 값을 넣는다(CI·새 개발 환경). 이때는 구글 로그인만 실패한다 */
    @Bean
    fun clientRegistrationRepository(): ReactiveClientRegistrationRepository {
        val google = properties.google
        if (!google.configured) log.warn { "GOOGLE_CLIENT_ID/GOOGLE_CLIENT_SECRET is empty — Google login will fail" }
        return InMemoryReactiveClientRegistrationRepository(
            CommonOAuth2Provider.GOOGLE.getBuilder(REGISTRATION_ID)
                .clientId(google.clientId.ifBlank { "not-configured" })
                .clientSecret(google.clientSecret.ifBlank { "not-configured" })
                // 개발 서버(5173)가 /api 를 8081 로 넘기므로 요청 주소로 추측하지 않고 웹 주소로 정한다
                .redirectUri(properties.webUrl(CALLBACK_PATH).toString())
                .build(),
        )
    }

    companion object {
        const val REGISTRATION_ID = "google"
        const val AUTHORIZATION_PATTERN = "/api/auth/oauth2/authorization/{registrationId}"
        const val CALLBACK_PATTERN = "/api/auth/oauth2/callback/{registrationId}"
        const val CALLBACK_PATH = "/api/auth/oauth2/callback/$REGISTRATION_ID"
    }
}
