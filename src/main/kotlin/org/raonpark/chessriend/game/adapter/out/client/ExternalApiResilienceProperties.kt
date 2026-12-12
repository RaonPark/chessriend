package org.raonpark.chessriend.game.adapter.out.client

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 외부 체스 API(Lichess · Chess.com) 복원력 설정.
 *
 * - [connectTimeoutMs] / [responseTimeoutMs]: WebClient Netty 연결·응답 헤더 타임아웃
 * - [maxRetries] / [initialBackoffMs] / [maxRetryAfterSeconds]: 429·5xx 재시도 정책
 * - [rateLimitWindowMs] / [lichessPermitsPerWindow] / [chessComPermitsPerWindow]: Outbound Rate Limit
 * - [circuitFailureThreshold] / [circuitOpenDurationMs]: 서킷 브레이커 임계치
 */
@ConfigurationProperties(prefix = "chess.external-api")
data class ExternalApiResilienceProperties(
    val connectTimeoutMs: Int = 5_000,
    val responseTimeoutMs: Long = 30_000,
    val maxRetries: Int = 2,
    val initialBackoffMs: Long = 500,
    val maxRetryAfterSeconds: Long = 10,
    val rateLimitWindowMs: Long = 1_000,
    val lichessPermitsPerWindow: Int = 2,
    val chessComPermitsPerWindow: Int = 2,
    val circuitFailureThreshold: Int = 5,
    val circuitOpenDurationMs: Long = 30_000,
)
