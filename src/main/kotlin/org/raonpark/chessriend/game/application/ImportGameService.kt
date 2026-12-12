package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.withContext
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.port.`in`.ImportGameUseCase
import org.raonpark.chessriend.game.port.out.ChessGameClient
import org.raonpark.chessriend.game.port.out.GameFetchCriteria
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.exception.ImportAlreadyInProgressException
import org.raonpark.chessriend.shared.exception.UnsupportedGameSourceException
import org.raonpark.chessriend.shared.resilience.DistributedLock
import org.springframework.stereotype.Service
import kotlin.time.Duration.Companion.minutes

private val log = KotlinLogging.logger {}

@Service
class ImportGameService(
    private val clients: List<ChessGameClient>,
    private val gameRepository: GameRepository,
    private val openingClassifier: OpeningClassifier,
    private val distributedLock: DistributedLock,
) : ImportGameUseCase {

    override fun importGames(source: GameSource, criteria: GameFetchCriteria): Flow<Game> {
        val client = clients.find { it.source == source }
            ?: throw UnsupportedGameSourceException(source.name)

        val lockKey = "import:${source.name}:${criteria.username.lowercase()}"

        return flow {
            val token = distributedLock.tryLock(lockKey, IMPORT_LOCK_TTL)
                ?: throw ImportAlreadyInProgressException(source.name, criteria.username)

            try {
                // max는 "저장될 새 게임 N개"를 의미. 중복 제거 후 take()로 적용해
                // 이미 임포트된 게임이 카운트를 갉아먹지 않도록 한다.
                // Flow 취소는 상류 WebClient까지 전파되어 API 호출이 조기에 중단됨.
                val newGames = client.fetchGames(criteria)
                    .filter { game -> !gameRepository.existsBySourceGameId(game.sourceGameId) }
                    // 오프닝은 플랫폼 이름 대신 리체스 표로 판정 — 플랫폼이 달라도 같은 이름으로 묶이도록
                    .map { game -> openingClassifier.classify(game.copy(ownerUsername = criteria.username)) }

                val limited = criteria.max?.let { newGames.take(it) } ?: newGames

                var saved = 0
                emitAll(
                    limited
                        .onStart { log.info { "game import started: source=$source username=${criteria.username} max=${criteria.max}" } }
                        .map { game -> gameRepository.save(game) }
                        .onEach { saved++ }
                        .onCompletion { cause ->
                            when (cause) {
                                null -> log.info { "game import completed: source=$source username=${criteria.username} saved=$saved" }
                                else -> log.warn(cause) { "game import aborted: source=$source username=${criteria.username} saved=$saved" }
                            }
                        },
                )
            } finally {
                withContext(NonCancellable) {
                    distributedLock.unlock(lockKey, token)
                }
            }
        }
    }

    companion object {
        private val IMPORT_LOCK_TTL = 10.minutes
    }
}
