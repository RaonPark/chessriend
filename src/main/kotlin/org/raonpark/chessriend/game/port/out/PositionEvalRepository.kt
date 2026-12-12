package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey

/**
 * PostgreSQL `position_eval_cache` 테이블 영속 포트 (로컬 L2 캐시용).
 */
interface PositionEvalRepository {
    suspend fun findByKey(key: PositionEvalKey): PositionEval?
    suspend fun upsert(key: PositionEvalKey, eval: PositionEval)
}
