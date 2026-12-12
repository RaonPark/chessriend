package org.raonpark.chessriend.game.adapter.out.client

import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import kotlinx.coroutines.flow.toList
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.port.out.GameFetchCriteria
import org.raonpark.chessriend.shared.exception.ExternalApiRateLimitException
import org.raonpark.chessriend.shared.exception.ExternalApiUserNotFoundException
import org.raonpark.chessriend.shared.resilience.LocalRateLimiter
import java.time.Clock

class ChessComClientTest : DescribeSpec({

    val objectMapper: ObjectMapper = jacksonObjectMapper()
    lateinit var mockServer: MockWebServer
    lateinit var client: ChessComClient

    beforeEach {
        mockServer = MockWebServer()
        mockServer.start()
        val baseUrl = mockServer.url("/").toString().trimEnd('/')
        val config = ChessComConfig(baseUrl = baseUrl, userAgent = "test")
        val support = ExternalApiClientSupport(
            rateLimiter = LocalRateLimiter(),
            props = ExternalApiResilienceProperties(maxRetries = 0, chessComPermitsPerWindow = 100),
            meterRegistry = SimpleMeterRegistry(),
            clock = Clock.systemUTC(),
        )
        client = ChessComClient(config, objectMapper, support)
    }

    afterEach {
        mockServer.close()
    }

    fun archivesResponse(baseUrl: String, username: String): String = """
        {"archives":["$baseUrl/pub/player/$username/games/2026/03","$baseUrl/pub/player/$username/games/2026/04"]}
    """.trimIndent()

    val sampleGame = """
    {
      "url": "https://www.chess.com/game/live/123456",
      "pgn": "[Event \"Live Chess\"]\n[White \"Magnus\"]\n[Black \"Hikaru\"]\n\n1. e4 e5 2. Nf3 Nc6 3. Bb5 1-0",
      "time_control": "180+2",
      "end_time": 1712700000,
      "rated": true,
      "uuid": "chesscom-game-001",
      "initial_setup": "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
      "fen": "r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3",
      "time_class": "blitz",
      "rules": "chess",
      "eco": "https://www.chess.com/openings/Ruy-Lopez",
      "white": {
        "rating": 2850,
        "result": "win",
        "username": "Magnus"
      },
      "black": {
        "rating": 2800,
        "result": "checkmated",
        "username": "Hikaru"
      }
    }
    """.trimIndent()

    describe("fetchGames") {
        it("아카이브에서 게임을 가져와 도메인으로 변환한다") {
            val baseUrl = mockServer.url("/").toString().trimEnd('/')

            // 1. 아카이브 목록 응답
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(archivesResponse(baseUrl, "testuser"))
                    .build()
            )
            // 2. 2026/04 (최신 월부터 조회하므로 먼저 요청됨)
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[$sampleGame]}""")
                    .build()
            )
            // 3. 2026/03
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[]}""")
                    .build()
            )

            val criteria = GameFetchCriteria(username = "testuser")
            val games = client.fetchGames(criteria).toList()

            games shouldHaveSize 1
            val game = games[0]
            game.source shouldBe GameSource.CHESS_COM
            game.sourceGameId shouldBe "chesscom-game-001"
            game.players.white.name shouldBe "Magnus"
            game.players.white.rating shouldBe 2850
            game.players.black.name shouldBe "Hikaru"
            game.players.black.rating shouldBe 2800
            game.result shouldBe GameResult.WHITE_WIN
            game.timeControl.initialTime.inWholeSeconds shouldBe 180
            game.timeControl.increment.inWholeSeconds shouldBe 2
            game.timeControl.category shouldBe TimeCategory.BLITZ
            game.moves.size shouldBe 5 // e4 e5 Nf3 Nc6 Bb5
            game.moves[0].san shouldBe "e4"
            game.moves[0].color shouldBe Color.WHITE
            game.moves[4].san shouldBe "Bb5"
            game.moves[4].color shouldBe Color.WHITE
        }

        it("월 내부 게임을 newest-first 순서로 emit한다 (chess.com API가 oldest-first로 내려주므로 뒤집어야 함)") {
            val baseUrl = mockServer.url("/").toString().trimEnd('/')
            // API는 end_time 오름차순 반환: [old, mid, new]
            val oldGame = sampleGame.replace("chesscom-game-001", "game-old").replace("1712700000", "1712000000")
            val midGame = sampleGame.replace("chesscom-game-001", "game-mid").replace("1712700000", "1712300000")
            val newGame = sampleGame.replace("chesscom-game-001", "game-new").replace("1712700000", "1712700000")
            val threeGames = """{"games":[$oldGame, $midGame, $newGame]}"""

            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(archivesResponse(baseUrl, "testuser"))
                    .build()
            )
            // 2026/04: 3 games
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(threeGames)
                    .build()
            )
            // 2026/03: empty
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[]}""")
                    .build()
            )

            val games = client.fetchGames(GameFetchCriteria(username = "testuser")).toList()

            games shouldHaveSize 3
            // newest-first: new → mid → old
            games[0].sourceGameId shouldBe "game-new"
            games[1].sourceGameId shouldBe "game-mid"
            games[2].sourceGameId shouldBe "game-old"
        }

        it("기간은 아카이브를 월로 고른 뒤 게임 종료 시각(end_time)으로 한 번 더 거른다") {
            val baseUrl = mockServer.url("/").toString().trimEnd('/')
            // 2026-04 한 달 안의 게임 3개 (end_time 오름차순): 5일, 15일, 25일 정오(UTC)
            val early = sampleGame.replace("chesscom-game-001", "apr-05").replace("1712700000", "1775390400")
            val middle = sampleGame.replace("chesscom-game-001", "apr-15").replace("1712700000", "1776254400")
            val late = sampleGame.replace("chesscom-game-001", "apr-25").replace("1712700000", "1777118400")

            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(archivesResponse(baseUrl, "testuser"))
                    .build()
            )
            // since 가 4월이라 2026/03 아카이브는 받지 않는다 → 4월 응답 하나만
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[$early, $middle, $late]}""")
                    .build()
            )

            val games = client.fetchGames(
                GameFetchCriteria(
                    username = "testuser",
                    since = java.time.Instant.parse("2026-04-10T00:00:00Z"),
                    until = java.time.Instant.parse("2026-04-20T00:00:00Z"),
                ),
            ).toList()

            games.map { it.sourceGameId } shouldBe listOf("apr-15")
            mockServer.requestCount shouldBe 2
        }

        it("oldestFirst 면 달도, 달 안의 게임도 오래된 순으로 내보낸다") {
            val baseUrl = mockServer.url("/").toString().trimEnd('/')
            val mar = sampleGame.replace("chesscom-game-001", "mar-only").replace("1712700000", "1773000000")
            val aprEarly = sampleGame.replace("chesscom-game-001", "apr-05").replace("1712700000", "1775390400")
            val aprLate = sampleGame.replace("chesscom-game-001", "apr-25").replace("1712700000", "1777118400")

            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(archivesResponse(baseUrl, "testuser"))
                    .build()
            )
            // 오래된 달(2026/03)을 먼저 요청한다
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[$mar]}""")
                    .build()
            )
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[$aprEarly, $aprLate]}""")
                    .build()
            )

            val games = client.fetchGames(GameFetchCriteria(username = "testuser", oldestFirst = true)).toList()

            games.map { it.sourceGameId } shouldBe listOf("mar-only", "apr-05", "apr-25")
            mockServer.takeRequest() // archives
            mockServer.takeRequest().url?.encodedPath shouldBe "/pub/player/testuser/games/2026/03"
        }

        it("since 와 종료 시각이 같은 게임은 포함한다 (마지막으로 가져온 게임 경계)") {
            val baseUrl = mockServer.url("/").toString().trimEnd('/')
            val boundary = sampleGame.replace("chesscom-game-001", "boundary").replace("1712700000", "1776254400")

            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(archivesResponse(baseUrl, "testuser"))
                    .build()
            )
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[$boundary]}""")
                    .build()
            )

            val games = client.fetchGames(
                GameFetchCriteria(username = "testuser", since = java.time.Instant.ofEpochSecond(1776254400)),
            ).toList()

            games.map { it.sourceGameId } shouldBe listOf("boundary")
        }

        it("max 제한은 클라이언트에서 적용하지 않고 전체를 emit한다 (서비스 계층 책임)") {
            val baseUrl = mockServer.url("/").toString().trimEnd('/')
            val twoGames = """{"games":[$sampleGame, ${sampleGame.replace("chesscom-game-001", "chesscom-game-002")}]}"""

            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(archivesResponse(baseUrl, "testuser"))
                    .build()
            )
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(twoGames)
                    .build()
            )
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[]}""")
                    .build()
            )

            val games = client.fetchGames(GameFetchCriteria(username = "testuser", max = 1)).toList()

            games shouldHaveSize 2
        }

        it("chess960 게임은 제외한다") {
            val baseUrl = mockServer.url("/").toString().trimEnd('/')
            val chess960Game = sampleGame.replace(""""rules": "chess"""", """"rules": "chess960"""")

            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(archivesResponse(baseUrl, "testuser"))
                    .build()
            )
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[$chess960Game]}""")
                    .build()
            )
            mockServer.enqueue(
                MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"games":[]}""")
                    .build()
            )

            val criteria = GameFetchCriteria(username = "testuser")
            val games = client.fetchGames(criteria).toList()

            games shouldHaveSize 0
        }
    }

    describe("에러 처리") {
        it("존재하지 않는 사용자는 ExternalApiUserNotFoundException") {
            mockServer.enqueue(
                MockResponse.Builder().code(404).build()
            )

            shouldThrow<ExternalApiUserNotFoundException> {
                client.fetchGames(GameFetchCriteria(username = "nobody")).toList()
            }
        }

        it("Rate limit 초과 시 ExternalApiRateLimitException") {
            mockServer.enqueue(
                MockResponse.Builder().code(429).build()
            )

            shouldThrow<ExternalApiRateLimitException> {
                client.fetchGames(GameFetchCriteria(username = "testuser")).toList()
            }
        }
    }
})
