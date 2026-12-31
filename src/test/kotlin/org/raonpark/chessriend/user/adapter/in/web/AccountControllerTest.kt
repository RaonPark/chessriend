package org.raonpark.chessriend.user.adapter.`in`.web

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.raonpark.chessriend.support.FakeGoogle
import org.raonpark.chessriend.user.domain.Account
import org.raonpark.chessriend.user.domain.AuthProvider.GOOGLE
import org.raonpark.chessriend.user.domain.LinkedIdentity
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.security.oauth2.client.registration.InMemoryReactiveClientRegistrationRepository
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.web.util.UriComponentsBuilder
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.URI
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** 계정 페이지의 요청을 실제 HTTP 로 확인한다. 구글만 [FakeGoogle] 로 바꾸고 보안 필터·DB·비밀번호 계산은 전부 실제 것이다 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
@Import(AccountControllerTest.TestConfig::class)
class AccountControllerTest(
    client: WebTestClient,
    users: UserRepository,
    hasher: PasswordHasher,
) : DescribeSpec({

    /** 요청 제한이 IP마다 세므로 테스트마다 다른 IP에서 온 것처럼 보낸다 */
    val lastIp = AtomicInteger()
    var ip = ""
    beforeEach { ip = "203.0.113.${lastIp.incrementAndGet()}" }

    fun send(method: HttpMethod, path: String, cookies: Map<String, String>, vararg body: Pair<String, String>) =
        client.method(method).uri(path)
            .cookies { jar ->
                cookies.forEach { (name, value) -> jar.set(name, value) }
                jar.set("XSRF-TOKEN", "csrf") // 앞 응답이 준 토큰이 섞여 있어도 헤더와 같은 값으로 맞춘다
            }
            .header("X-XSRF-TOKEN", "csrf")
            .header("X-Forwarded-For", ip)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(body.toMap())
            .exchange()

    fun post(path: String, cookies: Map<String, String>, vararg body: Pair<String, String>) =
        send(HttpMethod.POST, path, cookies, *body)

    fun WebTestClient.ResponseSpec.cookies(): Map<String, String> =
        returnResult(Void::class.java).responseCookies.toSingleValueMap().mapValues { it.value.value }

    suspend fun newUser(password: String? = "password-1"): User {
        val user = users.insertIfEmailFree("${UUID.randomUUID()}@example.com", "Alice").shouldNotBeNull()
        password?.let { users.setPassword(user.id, hasher.hash(Password(it))) }
        return user
    }

    fun tryLogin(user: User, password: String) =
        post("/api/auth/login", emptyMap(), "email" to user.email, "password" to password)

    fun login(user: User, password: String = "password-1") = tryLogin(user, password).expectStatus().isNoContent.cookies()

    fun refresh(cookies: Map<String, String>) =
        post("/api/auth/refresh", mapOf("refresh_token" to cookies.getValue("refresh_token"))).expectStatus()

    fun get(path: String, cookies: Map<String, String>) =
        client.get().uri(path).cookie("access_token", cookies.getValue("access_token")).exchange()

    fun newGoogle() = UUID.randomUUID().toString().let { FakeGoogle.Account(sub = it, email = "$it@other.org") }

    /** 구글로 떠난 뒤의 상태 — 구글 주소와, 돌아올 때 쓸 세션·로그인 쿠키 */
    data class Departure(val url: String, val session: String, val cookies: Map<String, String> = emptyMap())

    fun startLink(cookies: Map<String, String>, password: String = "password-1"): Departure {
        val response = post("/api/users/me/google/link", cookies, "password" to password).expectStatus().isOk
            .expectBody(GoogleLinkResponse::class.java).returnResult()
        return Departure(
            response.responseBody.shouldNotBeNull().authorizationUrl,
            response.responseCookies.getFirst("SESSION").shouldNotBeNull().value,
            cookies,
        )
    }

    fun startLogin(session: String? = null): Departure {
        val start = client.get().uri("/api/auth/oauth2/authorization/google")
            .apply { session?.let { cookie("SESSION", it) } }
            .exchange().expectStatus().isFound.returnResult(Void::class.java)
        return Departure(
            start.responseHeaders.location.toString(),
            start.responseCookies.getFirst("SESSION")?.value ?: session.shouldNotBeNull(),
        )
    }

    /** 구글에서 [account] 를 고르고 돌아온다. 돌아온 뒤의 주소와 쿠키를 준다 */
    fun comeBack(
        departure: Departure,
        account: FakeGoogle.Account,
        cookies: Map<String, String> = departure.cookies,
        result: String = "code=abc",
    ): Pair<String, Map<String, String>> {
        val query = UriComponentsBuilder.fromUri(URI.create(departure.url)).build().queryParams
        google.account = account
        google.nonce = query.getFirst("nonce").shouldNotBeNull()
        val callback = client.get()
            .uri { b -> URI.create("${b.path("/api/auth/oauth2/callback/google").build()}?$result&state=${query.getFirst("state")}") }
            .cookies { jar -> cookies.forEach { (name, value) -> jar.add(name, value) } }
            .cookie("SESSION", departure.session)
            .exchange()
            .expectStatus().isFound
            .returnResult(Void::class.java)
        return callback.responseHeaders.location.toString().removePrefix(WEB) to
            callback.responseCookies.toSingleValueMap().mapValues { it.value.value }
    }

    describe("내 계정") {
        it("비밀번호와 구글이 있는지 준다") {
            val user = newUser()
            val cookies = login(user)
            get("/api/users/me/account", cookies).expectStatus().isOk.expectBody()
                .json("""{"hasPassword":true,"google":null}""")

            comeBack(startLink(cookies), newGoogle().copy(email = "Alice.Kim@Other.org")).first shouldBe "/account?google=linked"

            get("/api/users/me/account", cookies).expectStatus().isOk.expectBody()
                .json("""{"hasPassword":true,"google":{"email":"alice.kim@other.org"}}""")
        }

        it("로그인하지 않으면 모두 401") {
            client.get().uri("/api/users/me/account").exchange().expectStatus().isUnauthorized
            listOf("/password", "/google/link", "/google/unlink").forEach { path ->
                post("/api/users/me$path", emptyMap(), "password" to "password-1").expectStatus().isUnauthorized
            }
        }
    }

    describe("닉네임") {
        it("바꾸면 앞뒤 공백을 뗀 새 닉네임을 주고, 다시 읽어도 그대로다") {
            val user = newUser()
            val cookies = login(user)
            send(HttpMethod.PATCH, "/api/users/me", cookies, "nickname" to " 라온 ").expectStatus().isOk
                .expectBody().jsonPath("$.nickname").isEqualTo("라온").jsonPath("$.id").isEqualTo(user.id.toString())
            get("/api/users/me", cookies).expectBody().jsonPath("$.nickname").isEqualTo("라온")
        }

        it("비었거나 51자면 400") {
            val cookies = login(newUser())
            listOf(" ", "a".repeat(51)).forEach {
                send(HttpMethod.PATCH, "/api/users/me", cookies, "nickname" to it).expectStatus().isBadRequest
            }
        }
    }

    describe("비밀번호") {
        fun change(cookies: Map<String, String>, current: String, new: String) =
            post("/api/users/me/password", cookies, "currentPassword" to current, "newPassword" to new)

        it("바꾸면 다른 기기는 로그아웃되고, 이 브라우저는 새 쿠키로 계속 쓴다") {
            val user = newUser()
            val phone = login(user)
            val laptop = login(user)

            val renewed = change(laptop, "password-1", "password-2").expectStatus().isNoContent.cookies()

            refresh(phone).isUnauthorized
            refresh(laptop).isUnauthorized
            refresh(renewed).isNoContent
            get("/api/users/me", renewed).expectStatus().isOk
            tryLogin(user, "password-1").expectStatus().isUnauthorized
            login(user, "password-2")
        }

        it("지금 비밀번호가 틀리면 400이고 아무것도 바뀌지 않는다. 새 비밀번호가 짧아도 400") {
            val user = newUser()
            val cookies = login(user)
            change(cookies, "wrong-password", "password-2").expectStatus().isBadRequest.cookies() shouldNotContainKey "access_token"
            change(cookies, "password-1", "short").expectStatus().isBadRequest
            refresh(cookies).isNoContent
            login(user)
        }

        it("10번 틀리면 맞는 비밀번호도 429. 로그인에서 틀린 횟수와 함께 센다") {
            val user = newUser()
            val cookies = login(user)
            repeat(5) { tryLogin(user, "wrong-password").expectStatus().isUnauthorized }
            repeat(5) { change(cookies, "wrong-password", "password-2").expectStatus().isBadRequest }
            change(cookies, "password-1", "password-2").expectStatus().isEqualTo(429)
                .expectHeader().valueEquals("Retry-After", "600")
        }
    }

    describe("구글 연결") {
        it("이메일이 다른 구글 계정을 잇고, 그다음부터 그 계정으로 로그인된다. 지금 로그인은 그대로다") {
            val user = newUser()
            val cookies = login(user)
            val account = newGoogle()
            val departure = startLink(cookies)
            departure.url shouldStartWith "https://accounts.google.com/o/oauth2/v2/auth"

            val (location, newCookies) = comeBack(departure, account)

            location shouldBe "/account?google=linked"
            newCookies shouldNotContainKey "access_token"
            refresh(cookies).isNoContent
            val (home, byGoogle) = comeBack(startLogin(), account)
            home shouldBe "/"
            get("/api/users/me", byGoogle).expectBody().jsonPath("$.id").isEqualTo(user.id.toString())
        }

        it("비밀번호가 틀리거나 없으면 구글로 보내지 않는다") {
            post("/api/users/me/google/link", login(newUser()), "password" to "wrong-password")
                .expectStatus().isBadRequest.expectCookie().doesNotExist("SESSION")

            val (_, onlyGoogle) = comeBack(startLogin(), newGoogle())
            post("/api/users/me/google/link", onlyGoogle, "password" to "password-1").expectStatus().isBadRequest
        }

        it("다른 사용자가 쓰는 구글 계정은 잇지 않고 알려 준다") {
            val account = newGoogle()
            comeBack(startLogin(), account).first shouldBe "/"
            val user = newUser()
            comeBack(startLink(login(user)), account).first shouldBe "/account?google=used"
            users.findAccount(user.id) shouldBe Account(hasPassword = true, google = null)
        }

        it("구글에서 취소하거나 이메일이 확인되지 않았으면 실패로 돌아온다") {
            val cookies = login(newUser())
            comeBack(startLink(cookies), newGoogle(), result = "error=access_denied").first shouldBe "/account?google=failed"
            comeBack(startLink(cookies), newGoogle().copy(emailVerified = false)).first shouldBe "/account?google=failed"
        }

        it("구글에 다녀오는 동안 비밀번호가 바뀌었으면 잇지 않는다") {
            val user = newUser()
            val departure = startLink(login(user))
            users.setPassword(user.id, hasher.hash(Password("password-2")))

            comeBack(departure, newGoogle()).first shouldBe "/account?google=failed"

            users.findAccount(user.id)?.google.shouldBeNull()
        }

        it("구글에서 계정을 고르게 한다. 로그인할 때는 묻지 않는다") {
            startLink(login(newUser())).url shouldContain "prompt=select_account"
            startLogin().url shouldNotContain "prompt="
        }

        it("연결을 시작한 사람이 로그아웃했거나 다른 사람이 로그인한 브라우저에서 마치면 잇지 않는다") {
            val alice = newUser()
            val bob = newUser()

            comeBack(startLink(login(alice)), newGoogle(), cookies = emptyMap()).first shouldBe "/login?error=google"
            comeBack(startLink(login(alice)), newGoogle(), cookies = login(bob)).first shouldBe "/account?google=failed"
            val loggedOut = login(alice).let { startLink(it).also { _ -> post("/api/auth/logout", it).expectStatus().isNoContent } }
            comeBack(loggedOut, newGoogle()).first shouldBe "/account?google=failed"

            listOf(alice, bob).forEach { users.findAccount(it.id)?.google.shouldBeNull() }
        }

        it("구글에 다녀오는 동안 서버 세션이 사라졌어도, 로그인한 브라우저에는 계정 페이지에서 알린다") {
            comeBack(startLink(login(newUser())).copy(session = "expired"), newGoogle()).first shouldBe "/account?google=failed"
        }

        it("연결을 그만둔 브라우저에서 다른 사람이 구글로 로그인하면, 앞 사람에게 이어지지 않고 자기 계정으로 로그인된다") {
            val alice = newUser()
            val abandoned = startLink(login(alice))
            val bob = newGoogle()

            val (location, cookies) = comeBack(startLogin(session = abandoned.session), bob)

            location shouldBe "/"
            get("/api/users/me", cookies).expectBody().jsonPath("$.email").isEqualTo(bob.email)
            users.findAccount(alice.id)?.google.shouldBeNull()
        }
    }

    describe("구글 연결 끊기") {
        it("끊으면 그 구글 계정으로 열려 있던 로그인까지 끊기고, 다시 구글로 들어와도 이 계정이 아니다") {
            val user = newUser()
            val account = newGoogle()
            comeBack(startLink(login(user)), account)
            val (_, oldOwner) = comeBack(startLogin(), account)
            val mine = login(user)

            val renewed = post("/api/users/me/google/unlink", mine, "password" to "password-1")
                .expectStatus().isNoContent.cookies()

            refresh(oldOwner).isUnauthorized
            refresh(renewed).isNoContent
            users.findAccount(user.id) shouldBe Account(hasPassword = true, google = null)
            val (_, again) = comeBack(startLogin(), account)
            get("/api/users/me", again).expectBody().jsonPath("$.email").isEqualTo(account.email)
        }

        it("비밀번호가 틀리면 끊지 않는다") {
            val user = newUser()
            val cookies = login(user)
            comeBack(startLink(cookies), newGoogle())
            post("/api/users/me/google/unlink", cookies, "password" to "wrong-password").expectStatus().isBadRequest
            users.findAccount(user.id)?.google.shouldNotBeNull()
        }

        it("비밀번호가 없는 계정은 로그인할 방법이 없어지므로 끊지 못한다") {
            val account = newGoogle()
            val (_, cookies) = comeBack(startLogin(), account)
            post("/api/users/me/google/unlink", cookies, "password" to "password-1").expectStatus().isBadRequest
            val userId = users.findByIdentity(GOOGLE, account.sub).shouldNotBeNull().id
            users.findAccount(userId) shouldBe Account(hasPassword = false, google = LinkedIdentity(account.email))
        }
    }
}) {
    @TestConfiguration
    class TestConfig {
        @Bean
        @Primary
        fun fakeGoogleRegistrations(): ReactiveClientRegistrationRepository =
            InMemoryReactiveClientRegistrationRepository(google.registration("$WEB/api/auth/oauth2/callback/google"))
    }

    companion object {
        const val WEB = "http://localhost:5173"
        val google = FakeGoogle()
        val postgres = PostgreSQLContainer("postgres:17").apply { start() }

        @DynamicPropertySource
        @JvmStatic
        fun configureProperties(registry: DynamicPropertyRegistry) {
            registry.add("server.forward-headers-strategy") { "framework" }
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
