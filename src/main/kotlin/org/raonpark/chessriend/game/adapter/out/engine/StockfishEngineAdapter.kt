package org.raonpark.chessriend.game.adapter.out.engine

import io.micrometer.core.instrument.MeterRegistry
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.raonpark.chessriend.game.port.out.PositionEvalCache
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

/**
 * [ChessEngine] 의 in-process Stockfish 구현.
 *
 * 일반 포지션 평가([evaluate])는 [PositionEvalCache] 를 먼저 조회해
 * 반복되는 오프닝·트랜스포지션에서 엔진 호출을 건너뛰고, 미스 시에만 [StockfishEnginePool] 을 사용한다.
 */
@Component
@EnableConfigurationProperties(ChessEngineProperties::class)
class StockfishEngineAdapter(
    private val pool: StockfishEnginePool,
    private val props: ChessEngineProperties,
    private val evalCache: PositionEvalCache,
    private val meterRegistry: MeterRegistry,
) : ChessEngine {

    override suspend fun evaluate(fen: String, depth: Int): PositionEval {
        val key = PositionEvalKey.from(fen = fen, depth = depth, multiPv = props.multiPv)
        evalCache.get(key)?.let { return it }

        val startNanos = System.nanoTime()
        val result = try {
            pool.borrow { proc -> proc.evaluate(fen, depth, props.perPositionTimeoutMs) }
        } finally {
            meterRegistry.timer(METRIC_EVAL_DURATION, "mode", "full")
                .record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS)
        }

        // 시간 초과로 depth 전에 멈춘 결과를 depth 키로 저장하면, 그 포지션은 이후 계속 얕은 평가로 분류된다
        if (result.completed) evalCache.put(key, result.eval)
        return result.eval
    }

    override suspend fun evaluateAmong(fen: String, depth: Int, moves: List<String>): PositionEval {
        // 빈 목록을 그대로 보내면 모든 수를 탐색해 "이 안에서만"이라는 뜻이 사라진다
        require(moves.isNotEmpty()) { "searchmoves must not be empty" }
        val startNanos = System.nanoTime()
        return try {
            pool.borrow { proc -> proc.evaluate(fen, depth, props.perPositionTimeoutMs, searchMoves = moves) }.eval
        } finally {
            meterRegistry.timer(METRIC_EVAL_DURATION, "mode", "searchmoves")
                .record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS)
        }
    }

    companion object {
        const val METRIC_EVAL_DURATION = "chessriend.engine.eval.duration"
    }
}
