package org.raonpark.chessriend.user.application

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.LoginBlockedException
import org.raonpark.chessriend.shared.exception.MailRequestLimitException
import org.raonpark.chessriend.shared.exception.SignupCodeLimitException
import org.raonpark.chessriend.shared.resilience.Cooldown
import org.raonpark.chessriend.shared.resilience.RateLimitDecision
import org.raonpark.chessriend.shared.resilience.RateLimiter
import org.raonpark.chessriend.user.domain.SecretTokens
import org.raonpark.chessriend.user.domain.SignupCode
import org.springframework.stereotype.Component
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * 인증 메일을 보내는 횟수 제한. 남의 메일함에 계속 보내거나 발송 한도를 다 쓰는 것을 막는다.
 * 가입된 이메일인지와 상관없이 똑같이 센다.
 */
@Component
class AuthMailLimiter(
    rateLimiter: RateLimiter,
    private val cooldown: Cooldown,
) {
    private val quota = EmailQuota(rateLimiter, "auth-mail", MAX_PER_NETWORK, MAX_PER_EMAIL_AND_NETWORK, MAX_PER_EMAIL, 1.hours)

    /** 메일을 보내기 전에 부른다 */
    suspend fun acquire(email: String, network: ClientNetwork) {
        val wait = cooldown.remaining(cooldownKey(email))
        if (wait.isPositive()) throw MailRequestLimitException(wait.toRetryAfterSeconds())
        quota.take(email, network) { throw MailRequestLimitException(it) }
    }

    /** 메일을 보낸 뒤에 부른다. [RESEND_AFTER] 동안 같은 이메일로 다시 보내지 못한다 */
    suspend fun sent(email: String) = cooldown.start(cooldownKey(email), RESEND_AFTER)

    private fun cooldownKey(email: String) = "auth-mail:email:${SecretTokens.sha256(email)}"

    companion object {
        val RESEND_AFTER = 60.seconds
        const val MAX_PER_NETWORK = 20
        const val MAX_PER_EMAIL_AND_NETWORK = 5
        const val MAX_PER_EMAIL = 10
    }
}

/**
 * 가입 코드를 확인하는 횟수 제한. 가입마다 다섯 번까지만 틀릴 수 있지만([SignupCode.MAX_FAILURES]) 새 코드를 받으면
 * 다시 다섯 번이라, 오래 반복하면 6자리를 맞혀 남의 이메일로 가입할 수 있다. 그래서 하루 동안의 횟수를 따로 센다.
 */
@Component
class SignupCodeLimiter(rateLimiter: RateLimiter) {
    private val quota = EmailQuota(rateLimiter, "signup-code", MAX_PER_NETWORK, MAX_PER_EMAIL_AND_NETWORK, MAX_PER_EMAIL, 1.days)

    /** 코드를 비교하기 전에 부른다. 맞은 횟수도 센다 */
    suspend fun acquire(email: String, network: ClientNetwork) =
        quota.take(email, network) { throw SignupCodeLimitException(it) }

    companion object {
        const val MAX_PER_NETWORK = 50
        const val MAX_PER_EMAIL_AND_NETWORK = 10
        const val MAX_PER_EMAIL = 20
    }
}

/**
 * 이메일 하나에 대한 횟수를 여러 네트워크에 걸쳐 센다.
 * 이메일만 세면 남이 그 횟수를 다 써서 주인을 막을 수 있어, 한 네트워크가 쓸 수 있는 몫을 [perEmailAndNetwork] 로 나눈다.
 */
private class EmailQuota(
    private val rateLimiter: RateLimiter,
    private val name: String,
    private val perNetwork: Int,
    private val perEmailAndNetwork: Int,
    private val perEmail: Int,
    private val window: Duration,
) {
    /** 막혔으면 다시 할 수 있을 때까지 남은 초로 [onDenied] 를 부른다 */
    suspend fun take(email: String, network: ClientNetwork, onDenied: (Long) -> Nothing) {
        // 키는 Redis 장애 로그에 찍히므로 이메일을 그대로 넣지 않는다
        val emailKey = SecretTokens.sha256(email)
        // 이메일은 마지막에 센다 — 막힌 네트워크가 남의 이메일 횟수까지 써 버리지 않게
        listOf(
            "$name:network:${network.value}" to perNetwork,
            "$name:email-network:$emailKey:${network.value}" to perEmailAndNetwork,
            "$name:email:$emailKey" to perEmail,
        ).forEach { (key, maxPermits) ->
            val decision = rateLimiter.tryAcquire(key, maxPermits, window)
            if (!decision.allowed) onDenied(decision.toRetryAfterSeconds())
        }
    }
}

/**
 * 비밀번호를 계속 틀리면 잠시 막는다. 이메일을 바꿔 가며 흔한 비밀번호를 넣어 보는 것도 네트워크마다 [MAX_PER_NETWORK] 번에서 막는다.
 *
 * 이메일만 세면 남이 일부러 틀려서 내 계정을 잠글 수 있어 네트워크와 함께 센다.
 * 저장된 비밀번호 해시도 키에 넣는다. 비밀번호를 재설정하면 키가 달라져 어느 네트워크에서든 바로 풀린다.
 */
@Component
class LoginAttemptLimiter(
    private val rateLimiter: RateLimiter,
    private val cooldown: Cooldown,
) {
    /**
     * 비밀번호를 비교하기 전에 부른다. 먼저 세므로 한꺼번에 여러 번 시도해도 횟수를 넘길 수 없다.
     *
     * @return 로그인에 성공하면 [succeeded] 에 넘길 키
     */
    suspend fun acquire(email: String, network: ClientNetwork, passwordHash: String?): String {
        val ofNetwork = rateLimiter.tryAcquire("login:network:${network.value}", MAX_PER_NETWORK, WINDOW)
        if (!ofNetwork.allowed) throw LoginBlockedException(ofNetwork.toRetryAfterSeconds())

        val key = "login:" + SecretTokens.sha256("$email|${network.value}|$passwordHash")
        val blocked = cooldown.remaining(key)
        if (blocked.isPositive()) throw LoginBlockedException(blocked.toRetryAfterSeconds())
        if (!rateLimiter.tryAcquire(key, MAX_FAILURES, WINDOW).allowed) {
            cooldown.start(key, BLOCK)
            throw LoginBlockedException(BLOCK.toRetryAfterSeconds())
        }
        return key
    }

    /** 틀린 횟수를 0으로 되돌린다 */
    suspend fun succeeded(key: String) = rateLimiter.reset(key)

    companion object {
        const val MAX_FAILURES = 10
        const val MAX_PER_NETWORK = 100
        private val WINDOW = 10.minutes
        private val BLOCK = 10.minutes
    }
}

private fun RateLimitDecision.toRetryAfterSeconds(): Long = retryAfterMillis.milliseconds.toRetryAfterSeconds()

/** 올림 — 내리면 `Retry-After` 만큼 기다려도 아직 막혀 있다 */
private fun Duration.toRetryAfterSeconds(): Long = (inWholeMilliseconds + 999) / 1000
