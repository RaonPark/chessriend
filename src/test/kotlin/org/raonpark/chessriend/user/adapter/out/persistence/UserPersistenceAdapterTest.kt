package org.raonpark.chessriend.user.adapter.out.persistence

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.user.domain.AuthProvider.GOOGLE
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.User
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 사용자·외부 계정·로그인 기록 — 세 테이블이 외래 키로 이어져 있어 함께 본다 */
@SpringBootTest
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
class UserPersistenceAdapterTest(
    users: UserPersistenceAdapter,
    sessions: LoginSessionPersistenceAdapter,
) : DescribeSpec({

    fun unique() = UUID.randomUUID().toString()
    suspend fun newUser(): User = users.insertIfEmailFree("${unique()}@example.com", "Alice").shouldNotBeNull()

    describe("사용자") {
        it("만들고 ID로 읽는다. 없는 ID면 null") {
            val user = newUser()
            users.findById(user.id) shouldBe user
            users.findById(-1L).shouldBeNull()
        }

        it("같은 이메일이 있으면 만들지 않고 null, 먼저 만든 사용자는 그대로다") {
            val user = newUser()
            users.insertIfEmailFree(user.email, "Bob").shouldBeNull()
            users.findById(user.id) shouldBe user
        }

        it("외부 계정으로 찾는다") {
            val user = newUser()
            val sub = unique()
            users.findByIdentity(GOOGLE, sub).shouldBeNull()
            users.addIdentity(user.id, GOOGLE, sub)
            users.findByIdentity(GOOGLE, sub) shouldBe user
        }
    }

    describe("로그인 기록") {
        val now = Instant.parse("2026-12-26T03:00:00Z")
        val day = Duration.ofDays(1)

        it("살아 있는 기록만 늘리고 사용자 ID를 준다") {
            val user = newUser()
            val hash = RefreshToken.generate().hash()
            sessions.insert(user.id, hash, now + day)

            sessions.extend(hash, now, now + day.multipliedBy(30)) shouldBe user.id
            // 원래라면 끝났을 시각에도 늘린 만큼 살아 있다
            sessions.extend(hash, now + day.multipliedBy(2), now + day.multipliedBy(32)) shouldBe user.id
        }

        it("만료 시각이 되면 늘리지 못한다") {
            val user = newUser()
            val hash = RefreshToken.generate().hash()
            sessions.insert(user.id, hash, now)
            sessions.extend(hash, now, now + day).shouldBeNull()
        }

        it("없는 해시면 null") {
            sessions.extend(RefreshToken.generate().hash(), now, now + day).shouldBeNull()
        }

        it("지운 기록은 다시 쓸 수 없고, 다른 기기의 기록은 남는다") {
            val user = newUser()
            val (phone, laptop) = List(2) { RefreshToken.generate().hash() }
            listOf(phone, laptop).forEach { sessions.insert(user.id, it, now + day) }

            sessions.deleteByTokenHash(phone)

            sessions.extend(phone, now, now + day).shouldBeNull()
            sessions.extend(laptop, now, now + day) shouldBe user.id
        }

        it("만료된 기록 정리는 그 사용자의 만료된 것만 지운다") {
            val (alice, bob) = List(2) { newUser() }
            val (expired, alive, others) = List(3) { RefreshToken.generate().hash() }
            sessions.insert(alice.id, expired, now)
            sessions.insert(alice.id, alive, now + day)
            sessions.insert(bob.id, others, now)

            sessions.deleteExpired(alice.id, now)

            val before = now - day // 만료 전 시각으로 조회하면 행이 남아 있는지만 본다
            sessions.extend(expired, before, now + day).shouldBeNull()
            sessions.extend(alive, before, now + day) shouldBe alice.id
            sessions.extend(others, before, now + day) shouldBe bob.id
        }
    }
}) {
    companion object {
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
