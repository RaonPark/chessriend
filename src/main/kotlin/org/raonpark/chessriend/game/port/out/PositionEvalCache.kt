package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey

/**
 * Stockfish 포지션(FEN) 평가 캐시 포트.
 *
 * 로컬에서는 Caffeine(L1) + PostgreSQL(L2), 프로덕션에서는 Reactive Redis 구현체로 전환한다.
 */
interface PositionEvalCache {
    suspend fun get(key: PositionEvalKey): PositionEval?
    suspend fun put(key: PositionEvalKey, eval: PositionEval)
}
