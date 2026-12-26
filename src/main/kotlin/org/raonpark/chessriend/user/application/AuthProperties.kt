package org.raonpark.chessriend.user.application

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI

/**
 * 로그인 설정. 시크릿이 로그에 남지 않게 `data class` 로 만들지 않는다(`toString` 에 값이 나온다).
 *
 * @property webBaseUrl 브라우저가 여는 웹 주소. 구글 리디렉션 주소와 쿠키의 `Secure` 를 정한다
 * @property jwtSecret 액세스 토큰 서명 키. 비면 시작할 때 무작위로 만든다
 * @property mailFrom 인증 메일을 보내는 주소. 비면 메일 발송이 실패한다
 */
@ConfigurationProperties(prefix = "chessriend.auth")
class AuthProperties(
    val webBaseUrl: URI = URI.create("http://localhost:5173"),
    val jwtSecret: String = "",
    val mailFrom: String = "",
    val google: Google = Google(),
) {
    init {
        require(webBaseUrl.scheme in setOf("http", "https") && webBaseUrl.host != null) {
            "chessriend.auth.web-base-url must be an absolute http(s) URL"
        }
        require(jwtSecret.isBlank() || jwtSecret.toByteArray().size >= MIN_JWT_SECRET_BYTES) {
            "chessriend.auth.jwt-secret must be at least $MIN_JWT_SECRET_BYTES bytes"
        }
    }

    /** 웹 주소 아래의 경로. 끝에 `/` 를 붙여 적은 주소도 받는다 */
    fun webUrl(path: String): URI = URI.create(webBaseUrl.toString().trimEnd('/') + path)

    class Google(
        val clientId: String = "",
        val clientSecret: String = "",
    ) {
        val configured: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank()
    }

    companion object {
        /** HS256 이 요구하는 최소 키 길이 */
        const val MIN_JWT_SECRET_BYTES = 32
    }
}
