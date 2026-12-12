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
import org.raonpark.chessriend.game.domain.ImportStatus
import org.raonpark.chessriend.game.port.`in`.ImportGameUseCase
import org.raonpark.chessriend.game.port.out.ChessGameClient
import org.raonpark.chessriend.game.port.out.GameFetchCriteria
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.exception.ImportAlreadyInProgressException
import org.raonpark.chessriend.shared.exception.ImportCooldownException
import org.raonpark.chessriend.shared.exception.UnsupportedGameSourceException
import org.raonpark.chessriend.shared.resilience.Cooldown
import org.raonpark.chessriend.shared.resilience.DistributedLock
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Service
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val log = KotlinLogging.logger {}

@Service
@EnableConfigurationProperties(ImportProperties::class)
class ImportGameService(
    private val clients: List<ChessGameClient>,
    private val gameRepository: GameRepository,
    private val openingClassifier: OpeningClassifier,
    private val distributedLock: DistributedLock,
    private val cooldown: Cooldown,
    private val importProperties: ImportProperties,
) : ImportGameUseCase {

    override fun importGames(source: GameSource, criteria: GameFetchCriteria): Flow<Game> {
        val client = clientFor(source)
        // 락과 쿨다운이 같은 키를 쓴다 (저장소 안에서는 접두어로 나뉜다)
        val key = importKey(source, criteria.username)

        return flow {
            val token = distributedLock.tryLock(key, IMPORT_LOCK_TTL)
                ?: throw ImportAlreadyInProgressException(source.name, criteria.username)

            try {
                // 락 안에서 본다 — 앞선 가져오기가 락을 풀기 전에 쿨다운을 걸므로 둘 사이에 틈이 없다
                val status = currentStatus(source, criteria.username, key)
                if (status.isCoolingDown) {
                    throw ImportCooldownException(source.name, criteria.username, status.cooldownRemainingSeconds)
                }
                val effectiveCriteria = withIncrementalSince(criteria, status)

                // max는 "저장될 새 게임 N개"를 의미. 중복 제거 후 take()로 적용해
                // 이미 임포트된 게임이 카운트를 갉아먹지 않도록 한다.
                // Flow 취소는 상류 WebClient까지 전파되어 API 호출이 조기에 중단됨.
                val newGames = client.fetchGames(effectiveCriteria)
                    .filter { game -> !gameRepository.existsBySourceGameId(game.sourceGameId) }
                    // 오프닝은 플랫폼 이름 대신 리체스 표로 판정 — 플랫폼이 달라도 같은 이름으로 묶이도록
                    .map { game -> openingClassifier.classify(game.copy(ownerUsername = criteria.username)) }

                val limited = effectiveCriteria.max?.let { newGames.take(it) } ?: newGames

                var saved = 0
                emitAll(
                    limited
                        .onStart { log.info { "game import started: source=$source username=${criteria.username} max=${criteria.max} since=${effectiveCriteria.since}" } }
                        .map { game -> gameRepository.save(game) }
                        .onEach { saved++ }
                        .onCompletion { cause ->
                            when (cause) {
                                null -> log.info { "game import completed: source=$source username=${criteria.username} saved=$saved" }
                                else -> log.warn(cause) { "game import aborted: source=$source username=${criteria.username} saved=$saved" }
                            }
                        },
                )
                // 여기까지 왔으면 성공. 외부 API 오류·닉네임 오타·중단(취소)이면 예외로 빠져 쿨다운을 걸지 않는다
                cooldown.start(key, importProperties.cooldownSeconds.seconds)
            } finally {
                withContext(NonCancellable) {
                    distributedLock.unlock(key, token)
                }
            }
        }
    }

    override suspend fun getImportStatus(source: GameSource, username: String): ImportStatus {
        clientFor(source) // PGN 처럼 온라인 가져오기가 없는 소스는 400
        require(username.isNotBlank()) { "username must not be blank" }
        return currentStatus(source, username, importKey(source, username))
    }

    private fun clientFor(source: GameSource): ChessGameClient =
        clients.find { it.source == source } ?: throw UnsupportedGameSourceException(source.name)

    private suspend fun currentStatus(source: GameSource, username: String, key: String) = ImportStatus(
        latestGameAt = gameRepository.findLatestPlayedAt(source, username),
        cooldownRemaining = cooldown.remaining(key),
    )

    /**
     * 기간을 하나도 고르지 않았으면 마지막으로 저장한 게임 다음부터 **오래된 순으로** 이어 받는다.
     * 최신부터 받으면 새 게임이 `max` 보다 많을 때 최신 N판만 들어오고 마지막 게임 시각이 그 끝으로 옮겨가
     * 사이의 게임을 다시는 받지 못한다. 오래된 순이면 다시 누를 때마다 이어서 받는다.
     * 경계의 그 게임도 다시 받지만(경계 포함) 중복 검사에서 걸러진다. 예전 게임은 기간을 골라 가져온다.
     */
    private fun withIncrementalSince(criteria: GameFetchCriteria, status: ImportStatus): GameFetchCriteria {
        if (criteria.since != null || criteria.until != null) return criteria
        val latest = status.latestGameAt ?: return criteria
        return criteria.copy(since = latest, oldestFirst = true)
    }

    companion object {
        private val IMPORT_LOCK_TTL = 10.minutes

        private fun importKey(source: GameSource, username: String) = "import:${source.name}:${username.lowercase()}"
    }
}
