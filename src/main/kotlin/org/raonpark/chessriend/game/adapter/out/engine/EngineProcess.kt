package org.raonpark.chessriend.game.adapter.out.engine

import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.springframework.stereotype.Component

/**
 * 풀에서 대여하는 단일 엔진 프로세스 계약.
 *
 * 실제 구현은 [UciStockfishProcess] 이며, 풀의 Bulkhead·재시작·취소 복구 로직을
 * 외부 Stockfish 바이너리 없이 단위 테스트할 수 있도록 추상화한다.
 */
interface EngineProcess {
    val isAlive: Boolean

    suspend fun evaluate(
        fen: String,
        depth: Int,
        timeoutMs: Long,
        searchMoves: List<String> = emptyList(),
    ): EngineSearchResult

    /**
     * 후보 수 여러 개(MultiPV — 프로세스를 띄울 때 정한 수)와 각 수순을 [depth] 까지 평가한다.
     * [timeoutMs] 를 넘으면 `stop` 하고 그때까지 끝난 깊이의 결과를 돌려준다.
     */
    suspend fun analyzeLines(fen: String, depth: Int, timeoutMs: Long): CandidateAnalysis

    /** 취소·오류 이후 프로세스가 `isready`/`readyok` 로 정상 응답하는지 확인한다. */
    suspend fun ensureReady(timeoutMs: Long): Boolean

    fun close()
}

/**
 * 한 번의 탐색 결과.
 *
 * [completed] 가 false 면 시간 초과로 `stop` 을 받아 요청한 depth 전에 끝난 결과다.
 * 분석은 이 값을 그대로 쓰되, 캐시는 "그 depth 의 평가"로 저장하면 안 된다.
 */
data class EngineSearchResult(
    val eval: PositionEval,
    val completed: Boolean,
)

fun interface EngineProcessFactory {
    fun start(props: ChessEngineProperties): EngineProcess
}

@Component
class UciEngineProcessFactory : EngineProcessFactory {
    override fun start(props: ChessEngineProperties): EngineProcess =
        UciStockfishProcess.start(props)
}
