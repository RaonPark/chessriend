package org.raonpark.chessriend.game.adapter.`in`.web

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.analysis.AnalysisProgress
import org.raonpark.chessriend.game.domain.analysis.AnalysisRequester
import org.raonpark.chessriend.game.port.`in`.GetGameAnalysisUseCase
import org.raonpark.chessriend.game.port.`in`.RunGameAnalysisUseCase
import org.raonpark.chessriend.shared.web.clientNetwork
import org.springframework.http.MediaType
import org.springframework.http.codec.ServerSentEvent
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/games/{gameId}/analysis")
class GameAnalysisController(
    private val getGameAnalysisUseCase: GetGameAnalysisUseCase,
    private val runGameAnalysisUseCase: RunGameAnalysisUseCase,
) {

    @GetMapping
    suspend fun getAnalysis(@PathVariable gameId: Long): GameAnalysisResponse =
        GameAnalysisResponse.from(getGameAnalysisUseCase.getAnalysis(gameId))

    /**
     * 백엔드 Stockfish 로 게임 전체를 분석하고 진행률/결과를 SSE 로 스트리밍.
     * - event: progress  data: { current, total }
     * - event: complete  data: GameAnalysisResponse
     *
     * EventSource 는 헤더를 붙일 수 없어 방문자 ID 를 쿼리로 받는다. 한도를 넘으면 스트림을 열지 않고 429.
     */
    @GetMapping("/run", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun runAnalysis(
        @PathVariable gameId: Long,
        @RequestParam(required = false) visitorId: String?,
        request: ServerHttpRequest,
    ): Flow<ServerSentEvent<Any>> {
        val visitor = VisitorId.parse(requireNotNull(visitorId) { "visitorId 파라미터가 필요합니다" })
        return runGameAnalysisUseCase.runAnalysis(gameId, AnalysisRequester(visitor, request.clientNetwork())).map { progress ->
            when (progress) {
                is AnalysisProgress.Progress -> sse(
                    "progress",
                    AnalysisProgressEvent(current = progress.current, total = progress.total),
                )

                is AnalysisProgress.Completed -> sse(
                    "complete",
                    GameAnalysisResponse.from(progress.analysis),
                )
            }
        }
    }

    /** 지금 분석을 시작할 수 있는지. 분석 실행은 EventSource 라 화면이 429 를 읽지 못하므로, 누르기 전에 이걸로 확인한다. */
    @GetMapping("/run/status")
    suspend fun getRunStatus(
        @PathVariable gameId: Long,
        @RequestHeader(PuzzleController.VISITOR_HEADER, required = false) visitorId: String?,
        request: ServerHttpRequest,
    ): AnalysisRunStatusResponse {
        val visitor = VisitorId.parse(requireNotNull(visitorId) { "${PuzzleController.VISITOR_HEADER} 헤더가 필요합니다" })
        return AnalysisRunStatusResponse.from(
            runGameAnalysisUseCase.getAvailability(gameId, AnalysisRequester(visitor, request.clientNetwork())),
        )
    }

    private fun sse(event: String, data: Any): ServerSentEvent<Any> =
        ServerSentEvent.builder<Any>().event(event).data(data).build()
}
