package org.raonpark.chessriend.game.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.raonpark.chessriend.game.adapter.out.engine.ChessEngineProperties
import org.springframework.stereotype.Component

/**
 * 진행 중인 게임 분석 수. 분석 풀을 함께 쓰는 전술 퍼즐 생성이 사용자가 기다리는 분석에 자리를 양보하게 한다.
 */
@Component
class AnalysisActivity(
    private val engineProperties: ChessEngineProperties,
) {
    private val running = MutableStateFlow(0)

    fun started() = running.update { it + 1 }

    fun finished() = running.update { it - 1 }

    /** 게임 분석이 풀을 다 쓰고 있으면 자리가 날 때까지 기다린다 */
    suspend fun awaitSpareEngine() {
        running.first { it < engineProperties.poolSize }
    }
}
