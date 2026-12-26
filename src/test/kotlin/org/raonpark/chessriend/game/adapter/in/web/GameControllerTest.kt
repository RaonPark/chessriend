package org.raonpark.chessriend.game.adapter.`in`.web

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.junit.jupiter.api.Test
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.port.`in`.GetGameUseCase
import org.raonpark.chessriend.game.port.`in`.GetOpeningSummaryUseCase
import org.raonpark.chessriend.game.port.`in`.ImportGameUseCase
import org.raonpark.chessriend.game.port.out.GameFetchCriteria
import org.raonpark.chessriend.shared.domain.PagedResult
import org.raonpark.chessriend.support.LoggedInWebTestClientConfig
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(GameControllerTest.TestConfig::class, LoggedInWebTestClientConfig::class)
class GameControllerTest {

    companion object {
        val postgres = PostgreSQLContainer("postgres:17").apply { start() }

        @DynamicPropertySource
        @JvmStatic
        fun configureProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.r2dbc.url") {
                "r2dbc:postgresql://${postgres.host}:${postgres.firstMappedPort}/${postgres.databaseName}"
            }
            registry.add("spring.r2dbc.username") { postgres.username }
            registry.add("spring.r2dbc.password") { postgres.password }
            registry.add("spring.flyway.url") { postgres.jdbcUrl }
            registry.add("spring.flyway.user") { postgres.username }
            registry.add("spring.flyway.password") { postgres.password }
        }
    }

    @Autowired
    lateinit var webTestClient: WebTestClient

    @Test
    fun `게임 목록을 페이지네이션으로 조회한다`() {
        webTestClient.get()
            .uri("/api/games?page=0&size=20")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.content").isArray
            .jsonPath("$.content[0].id").isEqualTo("1")
            .jsonPath("$.content[0].source").isEqualTo("LICHESS")
            .jsonPath("$.content[0].white.name").isEqualTo("Magnus")
            .jsonPath("$.content[0].finalFen").isEqualTo(FINAL_FEN)
            .jsonPath("$.page").isEqualTo(0)
            .jsonPath("$.size").isEqualTo(20)
            .jsonPath("$.totalElements").isEqualTo(1)
            .jsonPath("$.totalPages").isEqualTo(1)
            .jsonPath("$.hasNext").isEqualTo(false)
            .jsonPath("$.hasPrevious").isEqualTo(false)
    }

    @Test
    fun `오프닝 묶음(패밀리 → 변화)을 조회한다 (게임 ID 경로와 충돌하지 않음)`() {
        webTestClient.get().uri("/api/games/openings")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$[0].family").isEqualTo("Italian Game")
            .jsonPath("$[0].count").isEqualTo(13)
            .jsonPath("$[0].variations[0].variation").isEqualTo("Two Knights Defense")
            .jsonPath("$[0].variations[0].count").isEqualTo(7)
            .jsonPath("$[0].variations[1].variation").isEmpty
            .jsonPath("$[0].variations[1].count").isEqualTo(6)
            .jsonPath("$[1].family").isEqualTo("Modern Defense")
    }

    @Test
    fun `오프닝 패밀리·변화로 거른다`() {
        webTestClient.get()
            .uri { it.path("/api/games").queryParam("openingFamily", "Italian Game").queryParam("openingVariation", "Two Knights Defense").build() }
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalElements").isEqualTo(1)
    }

    @Test
    fun `오프닝 기본형(변화 이름 없음)으로 거른다`() {
        webTestClient.get()
            .uri { it.path("/api/games").queryParam("openingFamily", "Italian Game").queryParam("openingBase", true).build() }
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalElements").isEqualTo(1)
    }

    @Test
    fun `시간 분류를 여러 개 받고 분석한 게임만 거른다`() {
        webTestClient.get()
            .uri { it.path("/api/games").queryParam("timeCategory", "BULLET", "ULTRABULLET").queryParam("analyzed", true).build() }
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalElements").isEqualTo(1)
    }

    @Test
    fun `오프닝 머리판 — 대표 장면·수순, 전적, cp loss 평균`() {
        webTestClient.get()
            .uri { it.path("/api/games/openings/summary").queryParam("openingFamily", "Italian Game").queryParam("openingVariation", "Two Knights Defense").build() }
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.family").isEqualTo("Italian Game")
            .jsonPath("$.variation").isEqualTo("Two Knights Defense")
            .jsonPath("$.line.fen").isEqualTo(TWO_KNIGHTS_FEN)
            .jsonPath("$.line.moves.length()").isEqualTo(6)
            .jsonPath("$.wins").isEqualTo(5)
            .jsonPath("$.draws").isEqualTo(1)
            .jsonPath("$.losses").isEqualTo(2)
            .jsonPath("$.analyzedCount").isEqualTo(3)
            .jsonPath("$.avgAcpl").isEqualTo(41)
    }

    @Test
    fun `오프닝 머리판 — 표에 없는 이름·분석 없음이면 line·avgAcpl 이 빠진다`() {
        webTestClient.get()
            .uri { it.path("/api/games/openings/summary").queryParam("openingFamily", "Modern Defense").build() }
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.variation").doesNotExist()
            .jsonPath("$.line").doesNotExist()
            .jsonPath("$.losses").isEqualTo(3)
            .jsonPath("$.analyzedCount").isEqualTo(0)
            .jsonPath("$.avgAcpl").doesNotExist()
    }

    @Test
    fun `오프닝 머리판 — 패밀리가 없거나 변화와 기본형을 함께 보내면 400`() {
        webTestClient.get().uri("/api/games/openings/summary")
            .exchange()
            .expectStatus().isBadRequest
        webTestClient.get()
            .uri {
                it.path("/api/games/openings/summary").queryParam("openingFamily", "Italian Game")
                    .queryParam("openingVariation", "Two Knights Defense").queryParam("openingBase", true).build()
            }
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `패밀리 없이 변화만 보내면 400`() {
        webTestClient.get()
            .uri { it.path("/api/games").queryParam("openingVariation", "Two Knights Defense").build() }
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `게임 애칭·메모를 저장하면 정리된 값을 돌려준다`() {
        webTestClient.put().uri("/api/games/1/note")
            .bodyValue(mapOf("nickname" to " 에버그린 ", "memo" to "퀸 희생"))
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.nickname").isEqualTo("에버그린")
            .jsonPath("$.memo").isEqualTo("퀸 희생")
    }

    @Test
    fun `ID로 게임을 조회한다`() {
        webTestClient.get()
            .uri("/api/games/1")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.id").isEqualTo("1")
            .jsonPath("$.source").isEqualTo("LICHESS")
            .jsonPath("$.white.name").isEqualTo("Magnus")
            .jsonPath("$.result").isEqualTo("1-0")
            .jsonPath("$.totalMoves").isEqualTo(1)
    }

    @Test
    fun `존재하지 않는 게임 조회시 404를 반환한다`() {
        webTestClient.get()
            .uri("/api/games/999")
            .exchange()
            .expectStatus().isNotFound
    }

    @Test
    fun `PGN으로 게임을 생성한다`() {
        val pgn = "[Event \"Casual\"]\n[White \"Alice\"]\n[Black \"Bob\"]\n[Result \"1-0\"]\n\n1. e4 e5 2. Nf3 Nc6 1-0"
        webTestClient.post()
            .uri("/api/games/from-pgn")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("pgn" to pgn))
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.source").isEqualTo("PGN")
            .jsonPath("$.white.name").isEqualTo("Alice")
            .jsonPath("$.black.name").isEqualTo("Bob")
            .jsonPath("$.result").isEqualTo("1-0")
            .jsonPath("$.totalMoves").isEqualTo(4)
    }

    @Test
    fun `유효하지 않은 PGN은 400을 반환한다`() {
        webTestClient.post()
            .uri("/api/games/from-pgn")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("pgn" to "this is not a pgn"))
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `lichess 게임을 SSE 스트리밍으로 반환한다`() {
        val response = webTestClient.get()
            .uri("/api/games/import?source=LICHESS&username=testuser&max=1")
            .accept(MediaType.TEXT_EVENT_STREAM)
            .exchange()
            .expectStatus().isOk
            .expectHeader().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM)
            .returnResult(GameResponse::class.java)
            .responseBody
            .blockFirst()

        assert(response != null)
        assert(response!!.id == "1")
        assert(response.source == "LICHESS")
        assert(response.white.name == "Magnus")
        assert(response.black.name == "Hikaru")
        assert(response.result == "1-0")
        assert(response.totalMoves == 1)
        assert(response.finalFen == FINAL_FEN)
    }

    @Test
    fun `가져오기 상태를 조회한다 (가져온 게임이 없으면 latestGameAt 은 null)`() {
        webTestClient.get()
            .uri("/api/games/import/status?source=LICHESS&username=testuser")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.latestGameAt").isEqualTo("2026-12-10T21:30:00Z")
            .jsonPath("$.cooldownRemainingSeconds").isEqualTo(42)

        webTestClient.get()
            .uri("/api/games/import/status?source=LICHESS&username=newbie")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.latestGameAt").doesNotExist()
            .jsonPath("$.cooldownRemainingSeconds").isEqualTo(0)
    }

    @Test
    fun `가져오기 쿨다운이면 429 와 Retry-After 헤더를 돌려준다`() {
        webTestClient.get()
            .uri("/api/games/import?source=LICHESS&username=cooling")
            .accept(MediaType.TEXT_EVENT_STREAM)
            .exchange()
            .expectStatus().isEqualTo(429)
            .expectHeader().valueEquals("Retry-After", "37")
    }

    @TestConfiguration
    class TestConfig {

        private val testGame = Game(
            id = 1L,
            source = GameSource.LICHESS,
            sourceGameId = "test123",
            ownerUsername = "Magnus",
            players = Players(Player("Magnus", 2850), Player("Hikaru", 2800)),
            moves = listOf(
                Move(1, Color.WHITE, "e4", "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", 3.seconds, null),
            ),
            result = GameResult.WHITE_WIN,
            timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
            opening = Opening("C20", "King's Pawn"),
            pgn = "1. e4 1-0",
            playedAt = Instant.parse("2026-04-10T12:00:00Z"),
            importedAt = Instant.parse("2026-04-10T13:00:00Z"),
        )

        @Bean
        @Primary
        fun importGameUseCase(): ImportGameUseCase {
            val mock = mockk<ImportGameUseCase>()
            every { mock.importGames(GameSource.LICHESS, any<GameFetchCriteria>()) } returns flowOf(testGame)
            // 서비스는 구독할 때(flow 안에서) 쿨다운을 판정한다 — 같은 모양으로 흉내
            every { mock.importGames(GameSource.LICHESS, match { it.username == "cooling" }) } returns
                kotlinx.coroutines.flow.flow { throw org.raonpark.chessriend.shared.exception.ImportCooldownException("LICHESS", "cooling", 37) }
            coEvery { mock.getImportStatus(GameSource.LICHESS, "testuser") } returns
                ImportStatus(latestGameAt = Instant.parse("2026-12-10T21:30:00Z"), cooldownRemaining = 41_200.milliseconds)
            coEvery { mock.getImportStatus(GameSource.LICHESS, "newbie") } returns
                ImportStatus(latestGameAt = null, cooldownRemaining = kotlin.time.Duration.ZERO)
            return mock
        }

        @Bean
        @Primary
        fun getGameUseCase(): GetGameUseCase {
            val mock = mockk<GetGameUseCase>()
            coEvery { mock.getGames(0, 20, GameSearchCriteria()) } returns PagedResult(
                content = listOf(testGame),
                page = 0,
                size = 20,
                totalElements = 1,
                totalPages = 1,
            )
            coEvery { mock.getGames(0, 20, GameSearchCriteria(opening = OpeningFilter.Variation("Italian Game", "Two Knights Defense"))) } returns
                PagedResult(content = listOf(testGame), page = 0, size = 20, totalElements = 1, totalPages = 1)
            coEvery { mock.getGames(0, 20, GameSearchCriteria(opening = OpeningFilter.Base("Italian Game"))) } returns
                PagedResult(content = listOf(testGame), page = 0, size = 20, totalElements = 1, totalPages = 1)
            coEvery {
                mock.getGames(0, 20, GameSearchCriteria(timeCategories = setOf(TimeCategory.BULLET, TimeCategory.ULTRABULLET), analyzedOnly = true))
            } returns PagedResult(content = listOf(testGame), page = 0, size = 20, totalElements = 1, totalPages = 1)
            every { mock.finalFenOf(any()) } returns FINAL_FEN
            coEvery { mock.getGame(1L) } returns testGame
            coEvery { mock.updateNote(1L, " 에버그린 ", "퀸 희생") } returns GameNote("에버그린", "퀸 희생")
            coEvery { mock.getOpeningGroups() } returns listOf(
                OpeningFamilyCount(
                    family = "Italian Game",
                    count = 13,
                    variations = listOf(OpeningVariationCount("Two Knights Defense", 7), OpeningVariationCount(null, 6)),
                ),
                OpeningFamilyCount(family = "Modern Defense", count = 3, variations = listOf(OpeningVariationCount(null, 3))),
            )
            coEvery { mock.getGame(999L) } throws
                org.raonpark.chessriend.shared.exception.GameNotFoundException(999L)
            return mock
        }

        @Bean
        @Primary
        fun getOpeningSummaryUseCase(): GetOpeningSummaryUseCase {
            val mock = mockk<GetOpeningSummaryUseCase>()
            val twoKnights = OpeningFilter.Variation("Italian Game", "Two Knights Defense")
            coEvery { mock.getOpeningSummary(twoKnights) } returns OpeningSummary(
                filter = twoKnights,
                line = OpeningLine(moves = listOf("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6"), fen = TWO_KNIGHTS_FEN),
                record = OutcomeCounts(wins = 5, draws = 1, losses = 2),
                analyzedCount = 3,
                avgAcpl = 41,
            )
            val modern = OpeningFilter.Family("Modern Defense")
            coEvery { mock.getOpeningSummary(modern) } returns OpeningSummary(
                filter = modern,
                line = null,
                record = OutcomeCounts(wins = 0, draws = 0, losses = 3),
                analyzedCount = 0,
                avgAcpl = null,
            )
            return mock
        }
    }
}

private const val FINAL_FEN = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
private const val TWO_KNIGHTS_FEN = "r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4"
