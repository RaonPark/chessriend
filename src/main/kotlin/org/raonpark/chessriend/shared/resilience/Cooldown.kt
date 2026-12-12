package org.raonpark.chessriend.shared.resilience

import kotlin.time.Duration

/**
 * 키별 쿨다운. 어떤 일을 마친 뒤 일정 시간 같은 키로 다시 하지 못하게 막는다(예: 같은 닉네임 가져오기).
 *
 * [RateLimiter] 는 "시도"를 세지만, 쿨다운은 "성공한 뒤"에만 건다. 그래서 확인([remaining])과 시작([start])을 따로 부른다.
 * 로컬에서는 [LocalCooldown], 프로덕션에서는 [RedisCooldown] 을 쓴다.
 */
interface Cooldown {
    /** 남은 쿨다운. 걸려 있지 않으면 [Duration.ZERO]. */
    suspend fun remaining(key: String): Duration

    /** [ttl] 동안 쿨다운을 건다. 이미 걸려 있으면 지금부터 다시 센다. */
    suspend fun start(key: String, ttl: Duration)
}
