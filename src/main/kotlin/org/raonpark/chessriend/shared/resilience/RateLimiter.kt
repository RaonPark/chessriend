package org.raonpark.chessriend.shared.resilience

import kotlin.time.Duration

/**
 * Rate Limiter 판정 결과.
 *
 * @property allowed 요청 허용 여부
 * @property retryAfterMillis 거부되었을 때 다음 허용까지 남은 대기 시간(ms)
 */
data class RateLimitDecision(
    val allowed: Boolean,
    val retryAfterMillis: Long = 0,
)

/**
 * 키 기반 Rate Limiter 추상화.
 *
 * 로컬에서는 Caffeine 기반 인메모리 구현체([LocalRateLimiter]),
 * 프로덕션에서는 Reactive Redis Lua 스크립트 구현체([RedisRateLimiter])로 전환한다.
 */
interface RateLimiter {
    suspend fun tryAcquire(key: String, maxPermits: Int, window: Duration): RateLimitDecision

    /** 센 횟수를 버리고 처음부터 다시 센다 (예: 로그인에 성공하면 그동안 틀린 횟수를 지운다) */
    suspend fun reset(key: String)
}
