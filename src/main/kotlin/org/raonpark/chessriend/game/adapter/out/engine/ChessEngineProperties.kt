package org.raonpark.chessriend.game.adapter.out.engine

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 백엔드 Stockfish 엔진 설정.
 *
 * - [path]: stockfish 실행 파일 경로 (dev: brew, prod: 컨테이너 내 설치 경로)
 * - [depth]: 분석 깊이. 프론트 features/puzzle/constants.ts `PUZZLE_EVAL_DEPTH`(18)와 lockstep.
 * - [threads]/[hashMb]: 프로세스당 UCI 옵션. 프로세스 풀 방식이라 보통 Threads=1.
 * - [poolSize]: 동시 탐색 가능한 프로세스 수.
 * - [perPositionTimeoutMs]: 한 포지션 `go depth` 타임아웃.
 * - [maxWaitingRequests]: 풀 대기열 최대 허용 수(Bulkhead). 초과 시 즉시 `EngineBusyException`.
 * - [acquireTimeoutMs]: 풀에서 프로세스 대여를 기다리는 최대 시간(ms). 초과 시 `EngineBusyException`.
 * - [stopGraceTimeoutMs]: 코루틴 취소 시 `stop` 명령 후 정상 종료를 기다리는 유예 시간(ms).
 */
@ConfigurationProperties(prefix = "chess.engine")
data class ChessEngineProperties(
    val path: String = "/opt/homebrew/bin/stockfish",
    val depth: Int = 18,
    val threads: Int = 1,
    val hashMb: Int = 128,
    val poolSize: Int = 2,
    /** MultiPV 라인 수. 유일수 판정에 2순위가 필요해 2 (1이면 유일수는 판정되지 않음). */
    val multiPv: Int = 2,
    val perPositionTimeoutMs: Long = 15_000,
    val maxWaitingRequests: Int = 16,
    val acquireTimeoutMs: Long = 30_000,
    val stopGraceTimeoutMs: Long = 1_500,
)
