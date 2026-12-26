package org.raonpark.chessriend.user.adapter.`in`.web

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.longs.shouldBeInRange
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.raonpark.chessriend.shared.exception.MailDeliveryException
import org.raonpark.chessriend.support.MutableClock
import org.raonpark.chessriend.user.adapter.out.crypto.Argon2PasswordHasher
import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.SignupCode
import org.raonpark.chessriend.user.domain.SocialProfile
import org.raonpark.chessriend.user.port.`in`.LoginWithSocialUseCase
import org.raonpark.chessriend.user.port.out.AuthMailSender
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

/** 가입·로그인·재설정을 실제 HTTP 로 확인한다. 메일 발송만 [Mailbox] 로 바꾸고 DB·비밀번호 계산·보안 필터는 전부 실제 것이다 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
@Import(EmailAuthControllerTest.TestConfig::class)
class EmailAuthControllerTest(
    client: WebTestClient,
    socialLogin: LoginWithSocialUseCase,
) : DescribeSpec({

    /** 요청 제한이 IP마다 세므로 테스트마다 다른 IP에서 온 것처럼 보낸다 */
    val lastIp = AtomicInteger()
    var ip = ""
    beforeEach {
        ip = "203.0.113.${lastIp.incrementAndGet()}"
        mailbox.down = false
    }

    fun post(path: String, vararg body: Pair<String, String>): WebTestClient.ResponseSpec =
        client.post().uri("/api/auth$path")
            .cookie("XSRF-TOKEN", "csrf").header("X-XSRF-TOKEN", "csrf")
            .header("X-Forwarded-For", ip)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(body.toMap())
            .exchange()

    fun newEmail() = "${UUID.randomUUID()}@example.com"

    fun startSignup(email: String, password: String): String {
        var signupId = ""
        post("/signup", "email" to email, "password" to password)
            .expectStatus().isCreated
            .expectBody()
            .jsonPath("$.resendAfterSeconds").isEqualTo(60)
            .jsonPath("$.signupId").value<String> { signupId = it }
        return signupId
    }

    fun WebTestClient.ResponseSpec.loginCookies(): Map<String, String> =
        expectStatus().isNoContent.returnResult(Void::class.java).responseCookies.toSingleValueMap()
            .mapValues { it.value.value }

    fun signUp(email: String, password: String = "password-1"): Map<String, String> {
        val signupId = startSignup(email, password)
        return post("/signup/verify", "signupId" to signupId, "code" to mailbox.codeFor(email)).loginCookies()
    }

    fun login(email: String, password: String) = post("/login", "email" to email, "password" to password)

    fun userId(cookies: Map<String, String>): String {
        var id = ""
        client.get().uri("/api/users/me").cookie("access_token", cookies.getValue("access_token")).exchange()
            .expectStatus().isOk.expectBody().jsonPath("$.id").value<String> { id = it }
        return id
    }

    fun refresh(cookies: Map<String, String>) = client.post().uri("/api/auth/refresh")
        .cookie("XSRF-TOKEN", "csrf").header("X-XSRF-TOKEN", "csrf")
        .cookie("refresh_token", cookies.getValue("refresh_token"))
        .exchange()

    fun google(email: String) = SocialProfile(
        AuthProvider.GOOGLE, UUID.randomUUID().toString(), email, emailVerified = true, emailOwnerGuaranteed = true, name = "Alice",
    )

    fun wrong(code: String) = if (code == "000000") "000001" else "000000"

    describe("가입") {
        it("메일로 받은 코드를 넣으면 가입되고 바로 로그인된다. 이메일은 소문자, 닉네임은 @ 앞부분") {
            val email = newEmail()
            val cookies = signUp(email.uppercase().replace("EXAMPLE", "Example"))

            client.get().uri("/api/users/me").cookie("access_token", cookies.getValue("access_token")).exchange()
                .expectStatus().isOk
                .expectBody()
                .jsonPath("$.email").isEqualTo(email)
                .jsonPath("$.nickname").isEqualTo(email.substringBefore('@'))
            login(email, "password-1").expectStatus().isNoContent
        }

        it("코드를 넣기 전에는 로그인되지 않는다") {
            val email = newEmail()
            startSignup(email, "password-1")
            login(email, "password-1").expectStatus().isUnauthorized
        }

        it("네 번까지는 400이고, 다섯 번째로 틀리면 410. 그 뒤에는 맞는 코드도 받지 않는다") {
            val email = newEmail()
            val signupId = startSignup(email, "password-1")
            val code = mailbox.codeFor(email)
            fun verify(value: String) = post("/signup/verify", "signupId" to signupId, "code" to value).expectStatus()

            repeat(4) { verify(wrong(code)).isBadRequest }
            verify(wrong(code)).isEqualTo(410)
            verify(code).isEqualTo(410)
        }

        it("6자리 숫자가 아닌 코드는 400이고 횟수를 쓰지 않는다") {
            val email = newEmail()
            val signupId = startSignup(email, "password-1")
            repeat(6) { post("/signup/verify", "signupId" to signupId, "code" to "12").expectStatus().isBadRequest }
            post("/signup/verify", "signupId" to signupId, "code" to mailbox.codeFor(email)).expectStatus().isNoContent
        }

        it("같은 코드를 두 번 쓸 수 없고, 모르는 가입은 410") {
            val email = newEmail()
            val signupId = startSignup(email, "password-1")
            val code = mailbox.codeFor(email)
            post("/signup/verify", "signupId" to signupId, "code" to code).expectStatus().isNoContent
            post("/signup/verify", "signupId" to signupId, "code" to code).expectStatus().isEqualTo(410)
            post("/signup/verify", "signupId" to "unknown", "code" to code).expectStatus().isEqualTo(410)
            post("/signup/resend", "signupId" to "unknown").expectStatus().isEqualTo(410)
        }

        it("남이 내 이메일로 시작한 가입에는 내가 받은 코드가 맞지 않는다") {
            val email = newEmail()
            val mine = startSignup(email, "my-password")
            val myCode = mailbox.codeFor(email)
            val others = startSignup(newEmail(), "attacker-password")
            post("/signup/verify", "signupId" to others, "code" to myCode).expectStatus().isBadRequest
            post("/signup/verify", "signupId" to mine, "code" to myCode).expectStatus().isNoContent
        }

        it("코드를 10번 틀리면 새 코드를 받아도 하루 동안 막힌다. 다른 네트워크에서는 가입된다") {
            val email = newEmail()
            repeat(2) {
                val signupId = startSignup(email, "attacker-password")
                val code = mailbox.codeFor(email)
                repeat(5) { post("/signup/verify", "signupId" to signupId, "code" to wrong(code)) }
                clock.advance(61.seconds)
            }
            val signupId = startSignup(email, "attacker-password")
            post("/signup/verify", "signupId" to signupId, "code" to mailbox.codeFor(email)).expectStatus().isEqualTo(429)

            clock.advance(61.seconds)
            ip = "198.51.100.2"
            signUp(email)
        }

        it("60초 안에 다시 받으려 하면 429와 Retry-After") {
            val signupId = startSignup(newEmail(), "password-1")
            post("/signup/resend", "signupId" to signupId).expectStatus().isEqualTo(429)
                .expectHeader().value("Retry-After") { it.toLong() shouldBeInRange 1L..60L }
        }

        it("메일을 보내지 못하면 503이고, 바로 다시 시도할 수 있다") {
            val email = newEmail()
            mailbox.down = true
            post("/signup", "email" to email, "password" to "password-1").expectStatus().isEqualTo(503)
            mailbox.down = false
            startSignup(email, "password-1")
        }

        listOf(
            arrayOf("email" to "not-an-email", "password" to "password-1"),
            arrayOf("email" to "alice..b@example.com", "password" to "password-1"),
            arrayOf("email" to "alice@example.com", "password" to "1234567"),
            arrayOf("email" to "alice@example.com", "password" to "a".repeat(129)),
            arrayOf("email" to "alice@example.com"),
        ).forEach { body ->
            it("잘못된 값은 400: ${body.joinToString { (key, value) -> "$key=${value.take(16)}" }}") {
                post("/signup", *body).expectStatus().isBadRequest
            }
        }
    }

    describe("로그인") {
        it("비밀번호가 틀린 것과 가입되지 않은 이메일의 응답이 같다") {
            val email = newEmail().also { signUp(it) }
            listOf(email to "wrong-password", newEmail() to "password-1").forEach { (address, password) ->
                login(address, password).expectStatus().isUnauthorized
                    .expectCookie().doesNotExist("access_token")
                    .expectBody().jsonPath("$.message").isEqualTo("Email or password does not match")
            }
        }

        it("10번 틀리면 맞는 비밀번호도 429, 다른 IP에서는 로그인된다") {
            val email = newEmail().also { signUp(it) }
            repeat(10) { login(email, "wrong-password").expectStatus().isUnauthorized }
            login(email, "password-1").expectStatus().isEqualTo(429).expectHeader().valueEquals("Retry-After", "600")

            ip = "198.51.100.1"
            login(email, "password-1").expectStatus().isNoContent
        }

        it("CSRF 토큰이 없으면 403") {
            client.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(mapOf("email" to "alice@example.com", "password" to "password-1")).exchange()
                .expectStatus().isForbidden
        }
    }

    describe("비밀번호 재설정") {
        it("링크로 새 비밀번호를 정하면 모든 로그인이 끊기고, 막혀 있던 로그인도 풀린다") {
            val email = newEmail()
            val phone = signUp(email)
            repeat(11) { login(email, "wrong-password") }
            clock.advance(61.seconds) // 가입 메일을 보낸 뒤 60초 동안은 다시 보내지 않는다

            val token = mailbox.issueResetToken(email) { post("/password-reset", "email" to email).expectStatus().isNoContent }
            post("/password-reset/confirm", "token" to token, "password" to "password-2")
                .expectStatus().isNoContent
                .expectCookie().maxAge("access_token", Duration.ZERO)

            refresh(phone).expectStatus().isUnauthorized
            login(email, "password-1").expectStatus().isUnauthorized
            login(email, "password-2").expectStatus().isNoContent
            post("/password-reset/confirm", "token" to token, "password" to "password-3").expectStatus().isEqualTo(410)
        }

        it("옛 비밀번호를 비교하는 동안 재설정이 끝나면 그 로그인은 되지 않는다") {
            val email = newEmail()
            signUp(email)
            clock.advance(61.seconds)
            val token = mailbox.issueResetToken(email) { post("/password-reset", "email" to email).expectStatus().isNoContent }
            hasher.afterMatch = {
                hasher.afterMatch = {}
                post("/password-reset/confirm", "token" to token, "password" to "password-2").expectStatus().isNoContent
            }

            login(email, "password-1").expectStatus().isUnauthorized.expectCookie().doesNotExist("refresh_token")
        }

        it("가입되지 않은 이메일도 응답은 같고 메일은 가지 않는다") {
            val email = newEmail()
            post("/password-reset", "email" to email).expectStatus().isNoContent.expectBody().isEmpty
            Thread.sleep(300)
            mailbox.links[email].shouldBeNull()
        }

        it("모르는 링크는 410, 짧은 비밀번호는 400") {
            post("/password-reset/confirm", "token" to "unknown", "password" to "password-2").expectStatus().isEqualTo(410)
            post("/password-reset/confirm", "token" to "unknown", "password" to "short").expectStatus().isBadRequest
        }
    }

    describe("같은 이메일은 한 계정") {
        it("구글로 쓰던 사람이 이메일로 가입하면 그 계정에 비밀번호가 생기고, 구글 로그인도 끊기지 않는다") {
            val email = newEmail()
            val profile = google(email)
            val byGoogle = socialLogin.login(profile)

            val byEmail = signUp(email)

            userId(byEmail) shouldBe userId(mapOf("access_token" to byGoogle.accessToken.value))
            refresh(mapOf("refresh_token" to byGoogle.refreshToken.value)).expectStatus().isNoContent
        }

        it("이메일로 가입한 사람이 구글로 로그인하면 그 계정에 이어지고, 비밀번호도 그대로 쓴다") {
            val email = newEmail()
            val byEmail = signUp(email)
            val byGoogle = socialLogin.login(google(email.uppercase()))
            userId(mapOf("access_token" to byGoogle.accessToken.value)) shouldBe userId(byEmail)
            login(email, "password-1").expectStatus().isNoContent
        }

        it("이미 이메일로 가입한 사람이 다시 가입하면 새 비밀번호로 바뀌고 다른 기기는 로그아웃된다") {
            val email = newEmail()
            val before = signUp(email, "password-1")
            clock.advance(61.seconds)

            val after = signUp(email, "password-2")

            userId(after) shouldBe userId(before)
            refresh(before).expectStatus().isUnauthorized
            refresh(after).expectStatus().isNoContent
            login(email, "password-1").expectStatus().isUnauthorized
            login(email, "password-2").expectStatus().isNoContent
        }

        it("다시 가입해 비밀번호를 바꾸면 전에 받은 재설정 링크는 쓸 수 없다") {
            val email = newEmail()
            signUp(email, "password-1")
            clock.advance(61.seconds)
            val token = mailbox.issueResetToken(email) { post("/password-reset", "email" to email).expectStatus().isNoContent }
            clock.advance(61.seconds)

            signUp(email, "password-2")

            post("/password-reset/confirm", "token" to token, "password" to "password-3").expectStatus().isEqualTo(410)
            login(email, "password-2").expectStatus().isNoContent
        }

        it("구글로만 쓰던 사람도 재설정 링크로 비밀번호를 만들 수 있다") {
            val email = newEmail()
            socialLogin.login(google(email))
            login(email, "password-1").expectStatus().isUnauthorized
            val token = mailbox.issueResetToken(email) { post("/password-reset", "email" to email).expectStatus().isNoContent }
            post("/password-reset/confirm", "token" to token, "password" to "password-1").expectStatus().isNoContent
            login(email, "password-1").expectStatus().isNoContent
        }
    }
}) {
    /** 보낸 메일을 모아 두는 가짜 메일함 */
    class Mailbox : AuthMailSender {
        val codes = ConcurrentHashMap<String, SignupCode>()
        val links = ConcurrentHashMap<String, URI>()

        @Volatile var down = false

        override suspend fun sendSignupCode(email: String, code: SignupCode) {
            if (down) throw MailDeliveryException("mailbox is down")
            codes[email] = code
        }

        override suspend fun sendPasswordResetLink(email: String, link: URI) {
            links[email] = link
        }

        fun codeFor(email: String): String = codes[email.lowercase()].shouldNotBeNull().value

        /** 재설정 메일은 응답한 뒤에 나가므로 올 때까지 기다린다 */
        fun issueResetToken(email: String, request: () -> Unit): String {
            request()
            val deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos()
            while (links[email] == null && System.nanoTime() < deadline) Thread.sleep(20)
            return links[email].shouldNotBeNull().fragment.removePrefix("token=")
        }
    }

    /** 실제로 계산하고, 비교가 끝난 순간에 [afterMatch] 를 끼워 넣는다 */
    class InterruptibleHasher(private val delegate: PasswordHasher = Argon2PasswordHasher()) : PasswordHasher by delegate {
        @Volatile var afterMatch: () -> Unit = {}

        override suspend fun matches(password: Password, hash: String?): Boolean =
            delegate.matches(password, hash).also { withContext(Dispatchers.IO) { afterMatch() } }
    }

    @TestConfiguration
    class TestConfig {
        @Bean
        @Primary
        fun fakeMailSender(): AuthMailSender = mailbox

        @Bean
        @Primary
        fun testClock(): Clock = clock

        @Bean
        @Primary
        fun interruptibleHasher(): PasswordHasher = hasher
    }

    companion object {
        val mailbox = Mailbox()
        val hasher = InterruptibleHasher()
        val clock = MutableClock(System.currentTimeMillis())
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
