package org.raonpark.chessriend.game.adapter.out.engine

import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Component

/**
 * [ChessEngine] 의 in-process Stockfish 구현. 평가를 [StockfishEnginePool] 에 위임한다.
 */
@Component
@EnableConfigurationProperties(ChessEngineProperties::class)
class StockfishEngineAdapter(
    private val pool: StockfishEnginePool,
    private val props: ChessEngineProperties,
) : ChessEngine {

    override suspend fun evaluate(fen: String, depth: Int): PositionEval =
        pool.borrow { proc -> proc.evaluate(fen, depth, props.perPositionTimeoutMs) }

    override suspend fun evaluateAmong(fen: String, depth: Int, moves: List<String>): PositionEval {
        // 빈 목록을 그대로 보내면 모든 수를 탐색해 "이 안에서만"이라는 뜻이 사라진다
        require(moves.isNotEmpty()) { "searchmoves must not be empty" }
        return pool.borrow { proc -> proc.evaluate(fen, depth, props.perPositionTimeoutMs, searchMoves = moves) }
    }
}
