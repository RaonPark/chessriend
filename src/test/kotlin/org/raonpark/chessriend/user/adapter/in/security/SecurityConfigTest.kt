package org.raonpark.chessriend.user.adapter.`in`.security

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.raonpark.chessriend.support.FakeGoogle
import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.port.out.AccessTokenIssuer
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseCookie
import org.springframework.security.oauth2.client.registration.InMemoryReactiveClientRegistrationRepository
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.web.util.UriComponentsBuilder
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.URI
import java.time.Duration
import java.util.UUID

/**
 * 접근 규칙·CSRF·쿠키·구글 로그인을 실제 HTTP 로 확인한다.
 * 구글만 [FakeGoogle] 로 바꾸고 나머지(필터, DB, 토큰)는 전부 실제 것이다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
@Import(SecurityConfigTest.TestConfig::class)
class SecurityConfigTest(
    client: WebTestClient,
    accessTokens: AccessTokenIssuer,
    users: UserRepository,
) : DescribeSpec({

    val csrf = "csrf-value"

    fun WebTestClient.RequestHeadersSpec<*>.csrf() = apply {
        cookie("XSRF-TOKEN", csrf)
        header("X-XSRF-TOKEN", csrf)
    }

    /** 구글 로그인 시작 → (구글 화면은 건너뛰고) 콜백. 콜백의 응답을 돌려준다 */
    fun loginWithGoogle(account: FakeGoogle.Account, tamperState: Boolean = false): Callback {
        google.account = account
        val start = client.get().uri("/api/auth/oauth2/authorization/google").exchange()
            .expectStatus().isFound
            .returnResult(Void::class.java)
        val query = UriComponentsBuilder.fromUri(start.responseHeaders.location.shouldNotBeNull()).build().queryParams
        google.nonce = query.getFirst("nonce").shouldNotBeNull()
        val session = start.responseCookies.getFirst("SESSION").shouldNotBeNull().value
        // state 는 이미 URL 인코딩된 값이라 다시 인코딩하지 않는다
        val state = if (tamperState) "tampered" else query.getFirst("state").shouldNotBeNull()
        val callback = client.get()
            .uri { b -> URI.create("${b.path("/api/auth/oauth2/callback/google").build()}?code=abc&state=$state") }
            .cookie("SESSION", session)
            .exchange()
            .expectStatus().isFound
            .returnResult(Void::class.java)
        return Callback(callback.responseHeaders.location.toString(), callback.responseCookies.toSingleValueMap())
    }

    fun newAccount() = UUID.randomUUID().toString().let { FakeGoogle.Account(sub = it, email = "$it@Example.com") }

    beforeEach { google.tokenEndpointDown = false }

    describe("접근 규칙") {
        it("로그인하지 않으면 401을 기존 오류 모양으로 주고, CSRF 쿠키를 함께 준다") {
            client.get().uri("/api/games").exchange()
                .expectStatus().isUnauthorized
                .expectHeader().doesNotExist("WWW-Authenticate")
                .expectCookie().exists("XSRF-TOKEN")
                .expectCookie().httpOnly("XSRF-TOKEN", false)
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.error").isEqualTo("Unauthorized")
                .jsonPath("$.message").isEqualTo("Login required")
                .jsonPath("$.timestamp").exists()
        }

        listOf("/api/folders", "/api/puzzles/themes", "/api/users/me", "/v3/api-docs", "/actuator/metrics", "/api/no-such-path").forEach { path ->
            it("$path 는 로그인이 필요하다") {
                client.get().uri(path).exchange().expectStatus().isUnauthorized
            }
        }

        listOf("/api/patch-notes", "/actuator/health", "/actuator/prometheus").forEach { path ->
            it("$path 는 로그인 없이 열린다") {
                client.get().uri(path).exchange().expectStatus().isOk
            }
        }

        it("브라우저가 여는 요청(Accept: text/html)도 로그인 화면으로 넘기지 않고 401을 준다") {
            client.get().uri("/api/games").header("Accept", "text/html").exchange().expectStatus().isUnauthorized
        }

        it("액세스 토큰이 있으면 열린다") {
            client.get().uri("/api/folders").cookie("access_token", accessTokens.issue(1L).value).exchange()
                .expectStatus().isOk
        }

        it("잘못된 액세스 토큰은 공개 경로를 막지 않고, 로그인이 필요한 경로만 401이다") {
            client.get().uri("/api/patch-notes").cookie("access_token", "broken").exchange().expectStatus().isOk
            client.get().uri("/api/folders").cookie("access_token", "broken").exchange().expectStatus().isUnauthorized
        }
    }

    describe("CSRF") {
        val access = accessTokens.issue(1L).value

        it("로그인했어도 CSRF 토큰이 없으면 403") {
            listOf(HttpMethod.POST to "/api/folders", HttpMethod.PATCH to "/api/folders/1", HttpMethod.DELETE to "/api/folders/1")
                .forEach { (method, path) ->
                    client.method(method).uri(path).cookie("access_token", access).exchange()
                        .expectStatus().isForbidden
                        .expectBody().jsonPath("$.status").isEqualTo(403)
                }
        }

        it("쿠키와 헤더 값이 다르면 403") {
            client.delete().uri("/api/folders/1").cookie("access_token", access)
                .cookie("XSRF-TOKEN", csrf).header("X-XSRF-TOKEN", "other").exchange()
                .expectStatus().isForbidden
        }

        it("쿠키 값을 그대로 헤더로 보내면 통과한다 (없는 폴더라 404)") {
            client.delete().uri("/api/folders/1").cookie("access_token", access).csrf().exchange()
                .expectStatus().isNotFound
        }

        it("재발급과 로그아웃도 CSRF 토큰이 필요하다") {
            client.post().uri("/api/auth/refresh").exchange().expectStatus().isForbidden
            client.post().uri("/api/auth/logout").exchange().expectStatus().isForbidden
        }
    }

    describe("구글 로그인") {
        it("시작하면 웹 주소로 돌아오는 구글 로그인 화면으로 보낸다") {
            val location = client.get().uri("/api/auth/oauth2/authorization/google").exchange()
                .expectStatus().isFound
                .returnResult(Void::class.java).responseHeaders.location.shouldNotBeNull()
            location.toString() shouldStartWith "https://accounts.google.com/o/oauth2/v2/auth"
            val query = UriComponentsBuilder.fromUri(location).build().queryParams
            query.getFirst("redirect_uri") shouldBe REDIRECT_URI
            listOf("state", "nonce", "code_challenge").forEach { query.getFirst(it).shouldNotBeNull() }
        }

        it("성공하면 쿠키를 주고 / 로 보내며, 그 쿠키로 내 정보를 읽는다") {
            val account = newAccount()
            val callback = loginWithGoogle(account)

            callback.location shouldBe "http://localhost:5173/"
            val access = callback.cookies["access_token"].shouldNotBeNull()
            access.isHttpOnly shouldBe true
            access.isSecure shouldBe false // 웹 주소가 http
            access.sameSite shouldBe "Lax"
            access.path shouldBe "/"
            access.maxAge shouldBe Duration.ofMinutes(15)
            val refresh = callback.cookies["refresh_token"].shouldNotBeNull()
            refresh.isHttpOnly shouldBe true
            refresh.path shouldBe "/api/auth"
            refresh.maxAge shouldBe Duration.ofDays(30)

            client.get().uri("/api/users/me").cookie("access_token", access.value).exchange()
                .expectStatus().isOk
                .expectBody()
                .jsonPath("$.id").isNotEmpty
                .jsonPath("$.email").isEqualTo(account.email.lowercase())
                .jsonPath("$.nickname").isEqualTo("Alice")
        }

        it("다시 로그인해도 같은 사용자다") {
            fun idOf(callback: Callback): String {
                var id = ""
                client.get().uri("/api/users/me").cookie("access_token", callback.cookies.getValue("access_token").value)
                    .exchange().expectBody().jsonPath("$.id").value<String> { id = it }
                return id
            }
            val account = newAccount()
            idOf(loginWithGoogle(account)) shouldBe idOf(loginWithGoogle(account))
        }

        val failed = "http://localhost:5173/login?error=google"
        /** 다시 눌러도 똑같이 거절되므로, 이메일로 로그인하라고 알린다 */
        val registered = "http://localhost:5173/login?error=registered"

        it("state 가 다르면 로그인 페이지로 보낸다") {
            val callback = loginWithGoogle(newAccount(), tamperState = true)
            callback.location shouldBe failed
            callback.cookies shouldNotContainKey "access_token"
        }

        it("로그인을 시작하지 않고 콜백만 열어도, 동의를 취소해도 로그인 페이지로 보낸다") {
            listOf("code=abc&state=x", "error=access_denied&state=x", "").forEach { query ->
                client.get().uri("/api/auth/oauth2/callback/google?$query").exchange()
                    .expectStatus().isFound
                    .expectHeader().location(failed)
            }
        }

        it("구글이 응답하지 않으면 JSON 오류 대신 로그인 페이지로 보낸다") {
            google.tokenEndpointDown = true
            loginWithGoogle(newAccount()).location shouldBe failed
        }

        it("이메일이 확인되지 않은 계정은 로그인시키지 않는다") {
            val callback = loginWithGoogle(newAccount().copy(emailVerified = false))
            callback.location shouldBe failed
            callback.cookies shouldNotContainKey "access_token"
        }

        it("같은 이메일의 다른 구글 계정은 로그인시키지 않는다") {
            val first = newAccount()
            loginWithGoogle(first).location shouldBe "http://localhost:5173/"
            loginWithGoogle(first.copy(sub = "other-${first.sub}")).location shouldBe failed
        }

        // 회사·학교 메일처럼 주인이 바뀌는 주소는, 옛 주인의 구글 계정에도 email_verified 가 true 로 남아 있다
        it("같은 이메일의 사용자가 있어도 구글이 지금 주인임을 보장하지 않는 주소면 잇지 않는다") {
            val account = newAccount()
            val bob = users.insertIfEmailFree(account.email.lowercase(), "Bob").shouldNotBeNull()
            users.setPassword(bob.id, "hash")

            val callback = loginWithGoogle(account)

            callback.location shouldBe registered
            callback.cookies shouldNotContainKey "access_token"
            users.findByIdentity(AuthProvider.GOOGLE, account.sub).shouldBeNull()
        }

        it("Gmail 이나 Workspace 주소면 같은 이메일의 사용자에 잇는다") {
            val gmail = newAccount().let { it.copy(email = "${it.sub}@Gmail.com") }
            val workspace = newAccount().copy(hostedDomain = "example.com")
            listOf(gmail, workspace).forEach { account ->
                val user = users.insertIfEmailFree(account.email.lowercase(), "Bob").shouldNotBeNull()
                loginWithGoogle(account).location shouldBe "http://localhost:5173/"
                users.findByIdentity(AuthProvider.GOOGLE, account.sub) shouldBe user
            }
        }
    }

    describe("재발급과 로그아웃") {
        fun refresh(token: String?, access: String? = null) = client.post().uri("/api/auth/refresh").csrf()
            .apply { token?.let { cookie("refresh_token", it) }; access?.let { cookie("access_token", it) } }
            .exchange()

        it("리프레시 토큰으로 새 액세스 토큰을 받고, 로그아웃하면 더는 받지 못한다") {
            val token = loginWithGoogle(newAccount()).cookies.getValue("refresh_token").value

            val refreshed = refresh(token).expectStatus().isNoContent.returnResult(Void::class.java).responseCookies
            client.get().uri("/api/users/me").cookie("access_token", refreshed.getFirst("access_token").shouldNotBeNull().value)
                .exchange().expectStatus().isOk
            refreshed.getFirst("refresh_token")?.value shouldBe token

            client.post().uri("/api/auth/logout").csrf().cookie("refresh_token", token).exchange()
                .expectStatus().isNoContent
                .expectCookie().maxAge("access_token", Duration.ZERO)
                .expectCookie().maxAge("refresh_token", Duration.ZERO)
            refresh(token).expectStatus().isUnauthorized
        }

        it("서명이 바뀐 옛 액세스 토큰이 남아 있어도 재발급된다 (서버를 다시 띄운 뒤)") {
            val token = loginWithGoogle(newAccount()).cookies.getValue("refresh_token").value
            refresh(token, access = "signed.by.old-key").expectStatus().isNoContent
        }

        it("리프레시 토큰이 없거나 모르는 값이면 401과 함께 쿠키를 지운다") {
            listOf(null, "unknown").forEach { token ->
                refresh(token).expectStatus().isUnauthorized
                    .expectCookie().maxAge("access_token", Duration.ZERO)
                    .expectCookie().maxAge("refresh_token", Duration.ZERO)
            }
        }

        it("로그인하지 않았어도 로그아웃은 204") {
            client.post().uri("/api/auth/logout").csrf().exchange().expectStatus().isNoContent
        }
    }
}) {
    data class Callback(val location: String, val cookies: Map<String, ResponseCookie>)

    @TestConfiguration
    class TestConfig {
        @Bean
        @Primary
        fun fakeGoogleRegistrations(): ReactiveClientRegistrationRepository =
            InMemoryReactiveClientRegistrationRepository(google.registration(REDIRECT_URI))
    }

    companion object {
        const val REDIRECT_URI = "http://localhost:5173/api/auth/oauth2/callback/google"
        val google = FakeGoogle()
        val postgres = PostgreSQLContainer("postgres:17").apply { start() }

        @DynamicPropertySource
        @JvmStatic
        fun configureProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.r2dbc.url") {
                "r2dbc:postgresql://${postgres.host}:${postgres.firstMappedPort}/${postgres.databaseName}"
            }
            registry.add("spring.r2dbc.username") { postgres.username }
            registry.add("spring.r2dbc.password") { postgres.password }
            registry.add("spring.flyway.url") { postgres.jdbcUrl }
            registry.add("spring.flyway.user") { postgres.username }
            registry.add("spring.flyway.password") { postgres.password }
        }
    }
}
