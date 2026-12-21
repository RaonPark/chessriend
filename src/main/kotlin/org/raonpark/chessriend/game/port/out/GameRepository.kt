package org.raonpark.chessriend.game.port.out

import kotlinx.coroutines.flow.Flow
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameAnnotation
import org.raonpark.chessriend.game.domain.GameNote
import org.raonpark.chessriend.game.domain.GameSearchCriteria
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.Opening
import org.raonpark.chessriend.game.domain.OpeningCount
import org.raonpark.chessriend.game.domain.OpeningFilter
import org.raonpark.chessriend.game.domain.OutcomeCounts
import java.time.Instant

interface GameRepository {
    suspend fun save(game: Game): Game
    suspend fun existsBySourceGameId(sourceGameId: String): Boolean
    suspend fun findById(id: Long): Game?
    fun findAll(offset: Int, limit: Int, criteria: GameSearchCriteria): Flow<Game>
    suspend fun count(criteria: GameSearchCriteria): Long
    /** 오프닝 이름별 게임 수, 많은 순 (오프닝 없는 게임 제외) */
    suspend fun countByOpening(): List<OpeningCount>
    /** 이 오프닝 게임들의 소유자 관점 승·무·패 수 (목록의 결과 필터와 같은 규칙) */
    suspend fun countOutcomes(opening: OpeningFilter): OutcomeCounts
    /** 이 오프닝에서 분석을 저장했고 소유자 쪽을 아는 게임 → 소유자 색 */
    suspend fun findAnalyzedOwnerColors(opening: OpeningFilter): Map<Long, Color>
    suspend fun deleteById(id: Long)
    suspend fun deleteByIds(ids: List<Long>)
    suspend fun deleteAll()
    suspend fun updateAnnotations(id: Long, annotations: GameAnnotation)
    suspend fun updateNote(id: Long, note: GameNote)
    /** 오프닝만 바꾼다 (표 재판정 결과 반영) */
    suspend fun updateOpening(id: Long, opening: Opening?)
    /** 이 플랫폼·닉네임(대소문자 무시)으로 저장한 게임 중 가장 최근 `playedAt`. 없으면 null */
    suspend fun findLatestPlayedAt(source: GameSource, ownerUsername: String): Instant?
}
