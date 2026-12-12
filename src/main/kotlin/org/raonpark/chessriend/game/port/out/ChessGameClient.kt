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
    /**
     * true 면 오래된 게임부터 내보낸다(기본은 최신부터).
     * 새 게임만 가져오기에서 `max` 보다 새 게임이 많아도 사이가 비지 않게, 마지막 게임 다음부터 이어 받는 데 쓴다.
     */
    val oldestFirst: Boolean = false,
)

interface ChessGameClient {
    val source: GameSource
    fun fetchGames(criteria: GameFetchCriteria): Flow<Game>
}
