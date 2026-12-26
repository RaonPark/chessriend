package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.LoginBlockedException
import org.raonpark.chessriend.shared.exception.MailRequestLimitException
import org.raonpark.chessriend.shared.resilience.LocalCooldown
import org.raonpark.chessriend.shared.resilience.LocalRateLimiter
import org.raonpark.chessriend.support.MutableClock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** 제한 도구를 흉내 내지 않고 실제 로컬 구현과 시계로 본다 */
class AuthLimitersTest : DescribeSpec({
    val home = ClientNetwork("203.0.113.1")
    val cafe = ClientNetwork("198.51.100.1")

    describe("메일 제한") {
        fun setUp() = MutableClock().let { it to AuthMailLimiter(LocalRateLimiter(it), LocalCooldown(it)) }
        suspend fun AuthMailLimiter.mail(email: String, network: ClientNetwork) {
            acquire(email, network)
            sent(email)
        }

        it("보낸 뒤 60초 동안 같은 이메일로 보내지 못하고, 다른 이메일은 된다") {
            val (clock, limiter) = setUp()
            limiter.mail("a@example.com", home)
            clock.advance(1.seconds)

            shouldThrow<MailRequestLimitException> { limiter.acquire("a@example.com", cafe) }.retryAfterSeconds shouldBe 59
            shouldNotThrowAny { limiter.acquire("b@example.com", home) }

            clock.advance(59.seconds)
            shouldNotThrowAny { limiter.acquire("a@example.com", home) }
        }

        it("보내지 못했으면 기다리지 않고 바로 다시 시도할 수 있다") {
            val (_, limiter) = setUp()
            limiter.acquire("a@example.com", home)
            shouldNotThrowAny { limiter.acquire("a@example.com", home) }
        }

        it("같은 이메일은 1시간에 5통까지. 네트워크를 바꿔도 같이 세고, 30분을 쉬어도 풀리지 않는다") {
            val (clock, limiter) = setUp()
            repeat(5) {
                limiter.mail("a@example.com", ClientNetwork("net-$it"))
                clock.advance(1.minutes)
            }
            clock.advance(40.minutes)

            shouldThrow<MailRequestLimitException> { limiter.acquire("a@example.com", home) }.retryAfterSeconds shouldBe 15 * 60

            clock.advance(15.minutes)
            shouldNotThrowAny { limiter.acquire("a@example.com", home) }
        }

        it("같은 네트워크는 1시간에 20통까지. 막힌 네트워크는 남의 이메일 횟수를 쓰지 못한다") {
            val (_, limiter) = setUp()
            repeat(20) { limiter.acquire("user$it@example.com", home) }

            repeat(5) { shouldThrow<MailRequestLimitException> { limiter.acquire("victim@example.com", home) } }

            shouldNotThrowAny { repeat(5) { limiter.acquire("victim@example.com", cafe) } }
        }
    }

    describe("로그인 제한") {
        fun setUp() = MutableClock().let { it to LoginAttemptLimiter(LocalRateLimiter(it), LocalCooldown(it)) }
        val email = "a@example.com"

        it("10번 틀리면 10분 동안 막는다") {
            val (clock, limiter) = setUp()
            repeat(10) { limiter.acquire(email, home, "hash") }
            clock.advance(9.minutes)

            // 첫 시도부터가 아니라 막힌 때부터 10분
            shouldThrow<LoginBlockedException> { limiter.acquire(email, home, "hash") }.retryAfterSeconds shouldBe 600
            clock.advance(9.minutes)
            shouldThrow<LoginBlockedException> { limiter.acquire(email, home, "hash") }.retryAfterSeconds shouldBe 60
            clock.advance(1.minutes)
            shouldNotThrowAny { limiter.acquire(email, home, "hash") }
        }

        it("성공하면 틀린 횟수를 처음부터 다시 센다") {
            val (_, limiter) = setUp()
            repeat(9) { limiter.acquire(email, home, "hash") }
            limiter.succeeded(limiter.acquire(email, home, "hash"))
            shouldNotThrowAny { repeat(10) { limiter.acquire(email, home, "hash") } }
        }

        it("남이 다른 네트워크에서 막혀도 나는 로그인할 수 있다") {
            val (_, limiter) = setUp()
            repeat(10) { limiter.acquire(email, cafe, "hash") }
            shouldThrow<LoginBlockedException> { limiter.acquire(email, cafe, "hash") }
            shouldNotThrowAny { limiter.acquire(email, home, "hash") }
        }

        it("비밀번호를 재설정하면 바로 풀린다") {
            val (_, limiter) = setUp()
            repeat(10) { limiter.acquire(email, home, "old") }
            shouldThrow<LoginBlockedException> { limiter.acquire(email, home, "old") }
            shouldNotThrowAny { limiter.acquire(email, home, "new") }
        }

        it("가입되지 않은 이메일도 똑같이 막는다") {
            val (_, limiter) = setUp()
            repeat(10) { limiter.acquire(email, home, null) }
            shouldThrow<LoginBlockedException> { limiter.acquire(email, home, null) }
        }
    }
})
