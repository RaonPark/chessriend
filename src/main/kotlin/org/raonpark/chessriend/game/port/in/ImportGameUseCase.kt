package org.raonpark.chessriend.game.port.`in`

import kotlinx.coroutines.flow.Flow
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.ImportStatus
import org.raonpark.chessriend.game.port.out.GameFetchCriteria

interface ImportGameUseCase {
    fun importGames(source: GameSource, criteria: GameFetchCriteria): Flow<Game>

    /** 마지막으로 가져온 게임 시각과 남은 쿨다운. 화면이 가져오기 버튼을 켤지 정할 때 쓴다. */
    suspend fun getImportStatus(source: GameSource, username: String): ImportStatus
}
