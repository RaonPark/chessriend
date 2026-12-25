package org.raonpark.chessriend.game.application

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 게임 분석(서버 Stockfish) 동시 사용 한도. 0이면 그 한도를 끈다. 분석할 수 있는 게임 수는 제한하지 않는다.
 *
 * @property visitorConcurrent 방문자가 시작해 진행 중인 분석 수
 * @property ipConcurrent 같은 IP 에서 시작해 진행 중인 분석 수
 */
@ConfigurationProperties(prefix = "chess.analysis.limit")
data class AnalysisLimitProperties(
    val visitorConcurrent: Int = 1,
    val ipConcurrent: Int = 2,
) {
    init {
        require(visitorConcurrent >= 0 && ipConcurrent >= 0) { "chess.analysis.limit.* must not be negative" }
    }
}
