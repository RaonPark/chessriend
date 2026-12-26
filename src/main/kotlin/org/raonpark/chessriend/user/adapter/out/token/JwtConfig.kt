package org.raonpark.chessriend.user.adapter.out.token

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.user.application.AuthProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

private val log = KotlinLogging.logger {}

/** 액세스 토큰(HS256) 서명·검증. 두 빈이 같은 키를 쓴다 */
@Configuration
@EnableConfigurationProperties(AuthProperties::class)
class JwtConfig(properties: AuthProperties) {

    private val key: SecretKey = SecretKeySpec(secretBytes(properties.jwtSecret), "HmacSHA256")

    @Bean
    fun accessTokenEncoder(): JwtEncoder =
        NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build()

    @Bean
    fun accessTokenDecoder(): ReactiveJwtDecoder =
        NimbusReactiveJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build()

    private fun secretBytes(secret: String): ByteArray {
        if (secret.isNotBlank()) return secret.toByteArray()
        // 서버를 다시 띄우면 액세스 토큰은 무효가 되지만, 로그인 유지 기록은 DB에 있어 재발급으로 이어진다
        log.info { "chessriend.auth.jwt-secret is empty — using a random key for this run" }
        return ByteArray(AuthProperties.MIN_JWT_SECRET_BYTES).also(SecureRandom()::nextBytes)
    }
}
