package org.raonpark.chessriend.support

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider
import org.springframework.security.oauth2.client.registration.ClientRegistration
import java.time.Instant
import java.util.Date

/**
 * 구글 흉내 — 토큰 교환, 서명 키, 사용자 정보 주소만 이 서버로 돌린다.
 * ID 토큰은 실제처럼 RS256 으로 서명하므로 서명·발급자·nonce 검증이 그대로 돈다.
 */
class FakeGoogle : AutoCloseable {

    /** 다음 로그인에서 구글이 알려 줄 사용자 */
    @Volatile var account = Account("sub-default", "default@example.com")

    /** 로그인 시작 주소에 실려 온 nonce. ID 토큰에 그대로 돌려줘야 한다 */
    @Volatile var nonce: String = ""

    @Volatile var tokenEndpointDown = false

    private val key = RSAKeyGenerator(2048).keyID("test").generate()

    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/token" -> if (tokenEndpointDown) MockResponse(code = 503) else json(tokenResponse())
                "/certs" -> json(JWKSet(key.toPublicJWK()).toString())
                "/userinfo" -> json("""{"sub":"${account.sub}","email":"${account.email}","email_verified":${account.emailVerified},"name":"${account.name}"}""")
                else -> MockResponse(code = 404)
            }
        }
        start()
    }

    fun registration(redirectUri: String): ClientRegistration =
        CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId(CLIENT_ID)
            .clientSecret("test-secret")
            .redirectUri(redirectUri)
            .tokenUri(server.url("/token").toString())
            .jwkSetUri(server.url("/certs").toString())
            .userInfoUri(server.url("/userinfo").toString())
            .build()

    override fun close() = server.close()

    private fun json(body: String) = MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(body).build()

    private fun tokenResponse(): String {
        val now = Instant.now()
        val claims = JWTClaimsSet.Builder()
            .issuer("https://accounts.google.com")
            .audience(CLIENT_ID)
            .subject(account.sub)
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plusSeconds(3600)))
            .claim("nonce", nonce)
            .claim("email", account.email)
            .claim("email_verified", account.emailVerified)
            .claim("name", account.name)
            .claim("hd", account.hostedDomain)
            .build()
        val idToken = SignedJWT(JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.keyID).build(), claims)
            .apply { sign(RSASSASigner(key)) }
            .serialize()
        return """{"access_token":"google-access","token_type":"Bearer","expires_in":3599,"scope":"openid email profile","id_token":"$idToken"}"""
    }

    data class Account(
        val sub: String,
        val email: String,
        val emailVerified: Boolean = true,
        val name: String = "Alice",
        /** 구글 Workspace 계정이면 그 조직의 도메인 */
        val hostedDomain: String? = null,
    )

    companion object {
        const val CLIENT_ID = "test-client"
    }
}
