package org.raonpark.chessriend.user.application

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.LoginBlockedException
import org.raonpark.chessriend.shared.exception.MailRequestLimitException
import org.raonpark.chessriend.shared.resilience.Cooldown
import org.raonpark.chessriend.shared.resilience.RateLimiter
import org.raonpark.chessriend.user.domain.SecretTokens
import org.springframework.stereotype.Component
import kotlin.time.Duration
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
    private val rateLimiter: RateLimiter,
    private val cooldown: Cooldown,
) {
    /** 메일을 보내기 전에 부른다 */
    suspend fun acquire(email: String, network: ClientNetwork) {
        val wait = cooldown.remaining(emailKey(email))
        if (wait.isPositive()) throw MailRequestLimitException(wait.toRetryAfterSeconds())
        // 네트워크를 먼저 본다 — 막힌 쪽이 남의 이메일 횟수까지 써 버리지 않게
        take("auth-mail:network:${network.value}", MAX_PER_NETWORK)
        take(emailKey(email), MAX_PER_EMAIL)
    }

    /** 메일을 보낸 뒤에 부른다. [RESEND_AFTER] 동안 같은 이메일로 다시 보내지 못한다 */
    suspend fun sent(email: String) = cooldown.start(emailKey(email), RESEND_AFTER)

    private suspend fun take(key: String, maxPermits: Int) {
        val decision = rateLimiter.tryAcquire(key, maxPermits, WINDOW)
        if (!decision.allowed) {
            throw MailRequestLimitException(decision.retryAfterMillis.milliseconds.toRetryAfterSeconds())
        }
    }

    /** 키는 Redis 장애 로그에 찍히므로 이메일을 그대로 넣지 않는다 */
    private fun emailKey(email: String) = "auth-mail:email:${SecretTokens.sha256(email)}"

    companion object {
        val RESEND_AFTER = 60.seconds
        const val MAX_PER_EMAIL = 5
        const val MAX_PER_NETWORK = 20
        private val WINDOW = 1.hours
    }
}

/**
 * 비밀번호를 계속 틀리면 잠시 막는다.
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
        private val WINDOW = 10.minutes
        private val BLOCK = 10.minutes
    }
}

/** 올림 — 내리면 `Retry-After` 만큼 기다려도 아직 막혀 있다 */
private fun Duration.toRetryAfterSeconds(): Long = (inWholeMilliseconds + 999) / 1000
