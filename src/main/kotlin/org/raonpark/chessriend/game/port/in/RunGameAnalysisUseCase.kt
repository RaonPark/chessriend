package org.raonpark.chessriend.game.port.`in`

import kotlinx.coroutines.flow.Flow
import org.raonpark.chessriend.game.domain.analysis.AnalysisAvailability
import org.raonpark.chessriend.game.domain.analysis.AnalysisProgress
import org.raonpark.chessriend.game.domain.analysis.AnalysisRequester

/**
 * 백엔드에서 게임 전체를 Stockfish 로 분석하고 결과를 저장하는 유스케이스.
 * 진행률과 최종 결과를 [AnalysisProgress] 스트림으로 흘려보낸다.
 */
interface RunGameAnalysisUseCase {
    /**
     * 같은 게임이 분석 중이면 그 분석에 합류하고, 이미 저장된 분석이 있으면 그대로 돌려준다(둘 다 한도에서 세지 않는다).
     * 새로 시작해야 하는데 [requester] 가 한도를 넘었으면 첫 값을 내기 전에 예외로 끝난다.
     */
    fun runAnalysis(gameId: Long, requester: AnalysisRequester): Flow<AnalysisProgress>

    /** 지금 [gameId] 분석을 요청할 수 있는지 — 화면이 누르기 전에 확인한다 */
    suspend fun getAvailability(gameId: Long, requester: AnalysisRequester): AnalysisAvailability
}
