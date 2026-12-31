package org.raonpark.chessriend.game.port.out

import kotlinx.coroutines.flow.Flow
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.TimeCategory
import java.time.Instant

data class GameFetchCriteria(
    val username: String,
    val since: Instant? = null,
    val until: Instant? = null,
    val max: Int? = null,
    val timeCategory: TimeCategory? = null,
    val rated: Boolean? = null,
    val color: Color? = null,
    val vs: String? = null,
) {
    val hasPeriod: Boolean get() = since != null || until != null
}

interface ChessGameClient {
    val source: GameSource
    /** 조건에 맞는 게임을 최신부터 내보낸다. [GameFetchCriteria.max]는 여기서 적용하지 않는다 */
    fun fetchGames(criteria: GameFetchCriteria): Flow<Game>
}
