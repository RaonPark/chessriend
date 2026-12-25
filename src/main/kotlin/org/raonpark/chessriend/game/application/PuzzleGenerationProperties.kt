package org.raonpark.chessriend.game.application

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 퍼즐 생성 큐 설정 (`chess.puzzle`). 내 실수 퍼즐 엔진 설정(`chess.puzzle.mistake`)은 엔진 어댑터가 따로 읽는다.
 *
 * @property backfillOnStartup 서버가 뜨면 퍼즐이 아직 없는 분석 게임을 DB 에서 가져와 만든다
 * @property queueCapacity 종류마다 메모리에서 기다리는 게임 수. 넘친 게임은 큐가 빈 뒤 DB 에서 다시 가져온다
 * @property refillBatchSize DB 에서 한 번에 가져와 예약하는 게임 수
 */
@ConfigurationProperties(prefix = "chess.puzzle")
data class PuzzleGenerationProperties(
    val backfillOnStartup: Boolean = true,
    val queueCapacity: Int = 100,
    val refillBatchSize: Int = 20,
) {
    init {
        require(queueCapacity > 0) { "chess.puzzle.queue-capacity must be positive" }
        require(refillBatchSize > 0) { "chess.puzzle.refill-batch-size must be positive" }
    }
}
