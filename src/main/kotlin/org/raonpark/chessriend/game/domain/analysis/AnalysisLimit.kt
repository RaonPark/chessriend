package org.raonpark.chessriend.game.domain.analysis

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.shared.domain.ClientNetwork

/** 지금 게임 분석을 시작할 수 없는 이유. 프론트 `AnalysisBlockReason` 과 짝이다 */
enum class AnalysisBlockReason {
    /** 이미 시작한 분석이 끝나지 않았다 */
    CONCURRENT_LIMIT,
}

/** 분석을 요청한 쪽. 방문자 ID 는 쉽게 새로 만들 수 있어 [network] 로도 함께 센다 */
data class AnalysisRequester(
    val visitorId: VisitorId,
    val network: ClientNetwork,
)

/**
 * 지금 분석을 시작할 수 있는지.
 *
 * @property blockedBy 막힌 이유. 시작할 수 있으면 null
 */
data class AnalysisAvailability(
    val blockedBy: AnalysisBlockReason?,
)
