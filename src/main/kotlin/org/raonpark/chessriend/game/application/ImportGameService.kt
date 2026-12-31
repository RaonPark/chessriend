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

                val games = client.fetchGames(criteria)
                // 기간이 없으면 플랫폼의 최신 N판만 확인한다 → 중복을 거르기 전에 자른다.
                // 기간이 있으면 그 기간의 없는 게임을 N판 가져온다 → 거른 뒤에 자른다. 다시 가져오면 이어서 채운다.
                // 어느 쪽이든 Flow 취소가 상류 WebClient까지 전파되어 API 호출이 조기에 중단된다.
                val limited = if (criteria.hasPeriod) {
                    val missing = games.onlyMissing()
                    criteria.max?.let { missing.take(it) } ?: missing
                } else {
                    games.take(criteria.max ?: DEFAULT_LATEST_COUNT).onlyMissing()
                }

                var saved = 0
                emitAll(
                    limited
                        // 오프닝은 플랫폼 이름 대신 리체스 표로 판정 — 플랫폼이 달라도 같은 이름으로 묶이도록
                        .map { game -> openingClassifier.classify(game.copy(ownerUsername = criteria.username)) }
                        .onStart { log.info { "game import started: source=$source username=${criteria.username} max=${criteria.max} since=${criteria.since} until=${criteria.until}" } }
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

    private fun Flow<Game>.onlyMissing(): Flow<Game> =
        filter { game -> !gameRepository.existsBySourceGameId(game.sourceGameId) }

    companion object {
        private val IMPORT_LOCK_TTL = 10.minutes

        /** 기간도 경기 수도 없이 부르면 확인할 판수. 없으면 부를 때마다 전체 기록을 받는다. 가져오기 화면의 기본값과 같다 */
        private const val DEFAULT_LATEST_COUNT = 50

        private fun importKey(source: GameSource, username: String) = "import:${source.name}:${username.lowercase()}"
    }
}
