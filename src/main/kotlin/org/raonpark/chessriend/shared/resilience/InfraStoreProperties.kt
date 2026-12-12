package org.raonpark.chessriend.shared.resilience

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 캐시·Rate Limiter·분산 락 백엔드 선택 설정.
 *
 * - [store]: `local`(기본 — Caffeine + PostgreSQL + 인메모리 락/리미터) | `redis`(프로덕션 — Reactive Redis + Lua 스크립트)
 */
@ConfigurationProperties(prefix = "chessriend.infra")
data class InfraStoreProperties(
    val store: String = STORE_LOCAL,
    val localCache: LocalCacheProperties = LocalCacheProperties(),
    val redisCache: RedisCacheProperties = RedisCacheProperties(),
) {
    data class LocalCacheProperties(
        val maxSize: Long = 50_000,
        val expireAfterAccessMinutes: Long = 120,
    )

    data class RedisCacheProperties(
        val evalTtlHours: Long = 168,
    )

    companion object {
        const val STORE_LOCAL = "local"
        const val STORE_REDIS = "redis"
    }
}
