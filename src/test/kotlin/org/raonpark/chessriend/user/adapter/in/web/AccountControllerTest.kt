package org.raonpark.chessriend.user.adapter.`in`.web

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.nulls.shouldNotBeNull
import org.raonpark.chessriend.user.domain.AuthProvider.GOOGLE
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.SocialProfile
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.`in`.LoginWithSocialUseCase
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** 계정 페이지의 요청을 실제 HTTP 로 확인한다. 보안 필터·DB·비밀번호 계산은 전부 실제 것이다 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
class AccountControllerTest(
    client: WebTestClient,
    users: UserRepository,
    hasher: PasswordHasher,
    socialLogin: LoginWithSocialUseCase,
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

    suspend fun newUser(): User {
        val user = users.insertIfEmailFree("${UUID.randomUUID()}@example.com", "Alice").shouldNotBeNull()
        users.setPassword(user.id, hasher.hash(Password("password-1")))
        return user
    }

    fun tryLogin(user: User, password: String) =
        post("/api/auth/login", emptyMap(), "email" to user.email, "password" to password)

    fun login(user: User, password: String = "password-1") = tryLogin(user, password).expectStatus().isNoContent.cookies()

    fun refresh(cookies: Map<String, String>) =
        post("/api/auth/refresh", mapOf("refresh_token" to cookies.getValue("refresh_token"))).expectStatus()

    fun get(path: String, cookies: Map<String, String>) =
        client.get().uri(path).cookie("access_token", cookies.getValue("access_token")).exchange()

    it("로그인하지 않으면 401") {
        send(HttpMethod.PATCH, "/api/users/me", emptyMap(), "nickname" to "라온").expectStatus().isUnauthorized
        post("/api/users/me/password", emptyMap(), "currentPassword" to "password-1", "newPassword" to "password-2")
            .expectStatus().isUnauthorized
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

        it("이메일로 가입했으면 비밀번호가 있고, 구글로 가입했으면 없어서 바꿀 수 없다") {
            get("/api/users/me", login(newUser())).expectBody().jsonPath("$.hasPassword").isEqualTo(true)

            val sub = UUID.randomUUID().toString()
            val google = SocialProfile(GOOGLE, sub, "$sub@gmail.com", emailVerified = true, emailOwnerGuaranteed = true, name = "Bob")
            val byGoogle = mapOf("access_token" to socialLogin.login(google).accessToken.value)
            get("/api/users/me", byGoogle).expectBody().jsonPath("$.hasPassword").isEqualTo(false)
            change(byGoogle, "password-1", "password-2").expectStatus().isBadRequest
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
}) {
    companion object {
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
