package org.raonpark.chessriend.game.domain

import kotlin.math.roundToInt

/** 오프닝 표의 한 라인 — 수순(SAN)과 그 수순을 둔 뒤의 장면 */
data class OpeningLine(val moves: List<String>, val fen: String)

/** 소유자 관점 승·무·패 수 (목록의 결과 필터와 같은 규칙 — 소유자를 정할 수 없는 게임은 무승부에만 센다) */
data class OutcomeCounts(val wins: Long, val draws: Long, val losses: Long)

/**
 * 오프닝 머리판 — 고른 오프닝 전체의 전적과 내 쪽 cp loss 평균.
 * 목록의 결과·시간·분석 필터와 상관없이 그 오프닝의 게임 전체로 센다.
 *
 * @property line 오프닝 표에 [OpeningFilter.lineName] 이름의 라인이 없으면 null
 * @property analyzedCount cp loss 평균에 들어간 게임 수 — 분석했고 내가 어느 쪽인지 아는 게임
 * @property avgAcpl 게임별 내 쪽 cp loss의 평균(반올림). [analyzedCount]가 0이면 null
 */
data class OpeningSummary(
    val filter: OpeningFilter,
    val line: OpeningLine?,
    val record: OutcomeCounts,
    val analyzedCount: Int,
    val avgAcpl: Int?,
) {
    companion object {
        fun of(filter: OpeningFilter, line: OpeningLine?, record: OutcomeCounts, ownerAcpls: List<Int>) = OpeningSummary(
            filter = filter,
            line = line,
            record = record,
            analyzedCount = ownerAcpls.size,
            avgAcpl = ownerAcpls.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
        )
    }
}
