package org.raonpark.chessriend.user.adapter.out.persistence

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.raonpark.chessriend.user.domain.AuthProvider.GOOGLE
import org.raonpark.chessriend.user.domain.EmailSignup
import org.raonpark.chessriend.user.domain.LoginCredential
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.User
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.transaction.reactive.executeAndAwait
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 사용자·외부 계정·로그인 기록·이메일 가입·재설정 링크 — 서로 이어져 있어 함께 본다 */
@SpringBootTest
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
class UserPersistenceAdapterTest(
    users: UserPersistenceAdapter,
    sessions: LoginSessionPersistenceAdapter,
    signups: EmailSignupPersistenceAdapter,
    resets: PasswordResetPersistenceAdapter,
    transactions: TransactionalOperator,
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
            users.addIdentityIfFree(user.id, GOOGLE, sub) shouldBe true
            users.findByIdentity(GOOGLE, sub) shouldBe user
        }

        it("닉네임을 바꾼다") {
            val (alice, bob) = List(2) { newUser() }
            users.setNickname(alice.id, "라온")
            users.findById(alice.id) shouldBe alice.copy(nickname = "라온")
            users.findById(bob.id) shouldBe bob
        }

        it("이미 이어진 외부 계정이나, 같은 서비스의 두 번째 계정은 잇지 않는다") {
            val (alice, bob) = List(2) { newUser() }
            val sub = unique()
            users.addIdentityIfFree(alice.id, GOOGLE, sub) shouldBe true

            users.addIdentityIfFree(bob.id, GOOGLE, sub) shouldBe false
            users.addIdentityIfFree(alice.id, GOOGLE, unique()) shouldBe false
            users.findByIdentity(GOOGLE, sub) shouldBe alice
        }

        it("비밀번호는 정하기 전에는 null, 정한 뒤에는 그 사용자에게만 보인다") {
            val (alice, bob) = List(2) { newUser() }
            users.findCredential(alice.email) shouldBe LoginCredential(alice.id, null)

            users.setPassword(alice.id, "hash-1")

            users.findCredential(alice.email) shouldBe LoginCredential(alice.id, "hash-1")
            users.findCredential(bob.email) shouldBe LoginCredential(bob.id, null)
            users.findCredential("${unique()}@example.com").shouldBeNull()
        }

        it("비밀번호가 그대로일 때만 바꾼다") {
            val user = newUser()
            users.replacePassword(user.id, "hash-1", "hash-2") shouldBe false // 아직 비밀번호가 없다
            users.setPassword(user.id, "hash-1")
            users.findById(user.id) shouldBe user.copy(hasPassword = true)
            users.replacePassword(user.id, "hash-1", "hash-2") shouldBe true
            users.replacePassword(user.id, "hash-1", "hash-3") shouldBe false
            users.findCredential(user.email)?.passwordHash shouldBe "hash-2"
        }

        it("비밀번호가 그대로일 때만 잡는다") {
            val user = newUser()
            users.lockIfPasswordIs(user.id, "hash-1") shouldBe false
            users.setPassword(user.id, "hash-1")
            users.lockIfPasswordIs(user.id, "hash-1") shouldBe true
            users.setPassword(user.id, "hash-2")
            users.lockIfPasswordIs(user.id, "hash-1") shouldBe false
        }

        it("다른 트랜잭션이 비밀번호를 바꾸는 중이면 끝나기를 기다렸다가 바뀐 값으로 판단한다") {
            val user = newUser().also { users.setPassword(it.id, "hash-1") }
            val changed = CompletableDeferred<Unit>()
            coroutineScope {
                val change = launch {
                    transactions.executeAndAwait {
                        users.setPassword(user.id, "hash-2")
                        changed.complete(Unit)
                        delay(300)
                    }
                }
                changed.await()
                users.lockIfPasswordIs(user.id, "hash-1") shouldBe false
                change.join()
            }
        }
    }

    describe("이메일 가입") {
        val now = Instant.parse("2026-12-26T03:00:00Z")
        val later = now + Duration.ofMinutes(10)
        fun newSignup() = EmailSignup(unique(), "${unique()}@example.com", "password-hash", "code-1", later)

        it("확인할 때마다 횟수를 하나씩 쓰고, 다 쓰면 읽지 못한다") {
            val signup = newSignup().also { signups.insert(it) }

            signups.takeAttempt(signup.idHash, now, 2) shouldBe signup.copy(attempts = 1)
            signups.takeAttempt(signup.idHash, now, 2) shouldBe signup.copy(attempts = 2)
            signups.takeAttempt(signup.idHash, now, 2).shouldBeNull()
        }

        it("한꺼번에 확인해도 정한 횟수만 통과한다") {
            val signup = newSignup().also { signups.insert(it) }
            val passed = coroutineScope {
                List(20) { async { signups.takeAttempt(signup.idHash, now, 5) } }.awaitAll().filterNotNull()
            }
            passed.map { it.attempts }.sorted() shouldBe listOf(1, 2, 3, 4, 5)
        }

        it("만료 시각이 되면 읽지 못한다") {
            val signup = newSignup().also { signups.insert(it) }
            signups.takeAttempt(signup.idHash, later, 5).shouldBeNull()
        }

        it("새 코드로 바꾸면 횟수와 만료가 새로 시작하고, 이메일과 비밀번호는 그대로다") {
            val signup = newSignup().also { signups.insert(it) }
            signups.takeAttempt(signup.idHash, now, 1)

            signups.replaceCode(signup.idHash, "code-2", later + Duration.ofMinutes(10))

            signups.takeAttempt(signup.idHash, later, 1) shouldBe
                signup.copy(codeHash = "code-2", codeExpiresAt = later + Duration.ofMinutes(10), attempts = 1)
        }

        it("한 번만 지울 수 있고, 지우면 이메일도 찾지 못한다") {
            val signup = newSignup().also { signups.insert(it) }
            signups.findEmail(signup.idHash) shouldBe signup.email
            signups.delete(signup.idHash) shouldBe true
            signups.delete(signup.idHash) shouldBe false
            signups.findEmail(signup.idHash).shouldBeNull()
        }

        it("정한 시각보다 먼저 시작한 가입만 지운다") {
            val signup = newSignup().also { signups.insert(it) }
            signups.deleteCreatedBefore(Instant.now() - Duration.ofDays(1))
            signups.findEmail(signup.idHash) shouldBe signup.email
            signups.deleteCreatedBefore(Instant.now() + Duration.ofDays(1))
            signups.findEmail(signup.idHash).shouldBeNull()
        }
    }

    describe("재설정 링크") {
        val now = Instant.parse("2026-12-26T03:00:00Z")
        val later = now + Duration.ofMinutes(30)

        it("한 번만 쓸 수 있다") {
            val user = newUser()
            val hash = unique().also { resets.insert(user.id, it, later) }
            resets.isUsable(hash, now) shouldBe true
            resets.consume(hash, now) shouldBe user.id
            resets.isUsable(hash, now) shouldBe false
            resets.consume(hash, now).shouldBeNull()
        }

        it("만료 시각이 되면 쓰지 못한다") {
            val hash = unique().also { resets.insert(newUser().id, it, later) }
            resets.isUsable(hash, later) shouldBe false
            resets.consume(hash, later).shouldBeNull()
        }

        it("사용자별로 지우고, 만료된 것만 정리한다") {
            val (alice, bob) = List(2) { newUser() }
            val (first, second, others, expired) = List(4) { unique() }
            listOf(first, second).forEach { resets.insert(alice.id, it, later) }
            resets.insert(bob.id, others, later)
            resets.insert(bob.id, expired, now)

            resets.deleteByUser(alice.id)
            resets.deleteExpired(now)

            val before = now - Duration.ofDays(1) // 만료 전 시각으로 조회하면 행이 남아 있는지만 본다
            listOf(first, second, expired).forEach { resets.isUsable(it, before) shouldBe false }
            resets.isUsable(others, before) shouldBe true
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

        it("사용자의 기록을 모두 지우면 모든 기기에서 로그아웃되고, 다른 사용자는 그대로다") {
            val (alice, bob) = List(2) { newUser() }
            val (phone, laptop, others) = List(3) { RefreshToken.generate().hash() }
            listOf(phone, laptop).forEach { sessions.insert(alice.id, it, now + day) }
            sessions.insert(bob.id, others, now + day)

            sessions.deleteByUser(alice.id)

            listOf(phone, laptop).forEach { sessions.extend(it, now, now + day).shouldBeNull() }
            sessions.extend(others, now, now + day) shouldBe bob.id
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
