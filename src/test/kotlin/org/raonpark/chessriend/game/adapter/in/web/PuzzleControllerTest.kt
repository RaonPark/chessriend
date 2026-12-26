package org.raonpark.chessriend.game.adapter.`in`.web

import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameResult
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.Player
import org.raonpark.chessriend.game.domain.Players
import org.raonpark.chessriend.game.domain.TimeCategory
import org.raonpark.chessriend.game.domain.Move
import org.raonpark.chessriend.game.domain.TimeControl
import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.GamePhase
import org.raonpark.chessriend.game.domain.puzzle.CandidateGrade
import org.raonpark.chessriend.game.domain.puzzle.MistakeCandidate
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleCounts
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleScope
import org.raonpark.chessriend.game.domain.puzzle.PuzzleOutcome
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.domain.puzzle.PuzzleWithGame
import org.raonpark.chessriend.game.port.`in`.GetPuzzleUseCase
import org.raonpark.chessriend.game.port.`in`.RecordPuzzleAttemptUseCase
import org.raonpark.chessriend.shared.exception.PuzzleNotFoundException
import org.raonpark.chessriend.support.LoggedInWebTestClientConfig
import org.springframework.http.MediaType
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@Import(PuzzleControllerTest.TestConfig::class, LoggedInWebTestClientConfig::class)
class PuzzleControllerTest {

    companion object {
        const val VISITOR = "3f2a8a3c-6a8e-4c43-9a0d-6f1d2a4b5c6d"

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

    @Autowired
    lateinit var recordPuzzleAttemptUseCase: RecordPuzzleAttemptUseCase

    @BeforeEach
    fun resetRecordCalls() = clearMocks(recordPuzzleAttemptUseCase, answers = false)

    @Test
    fun `GET random 은 퍼즐과 전체 퍼즐 수를 돌려준다`() {
        webTestClient.get()
            .uri("/api/puzzles/random")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalCount").isEqualTo(3)
            .jsonPath("$.remainingCount").isEqualTo(3)
            .jsonPath("$.puzzle.id").isEqualTo("7")
            .jsonPath("$.puzzle.color").isEqualTo("BLACK")
            .jsonPath("$.puzzle.lastMove").isEqualTo("g1g2")
            .jsonPath("$.puzzle.lastMoveSan").isEqualTo("Rg2")
            .jsonPath("$.puzzle.opponentClassification").isEqualTo("blunder")
            .jsonPath("$.puzzle.solution.length()").isEqualTo(3)
            .jsonPath("$.puzzle.solution[0]").isEqualTo("h3h2")
            .jsonPath("$.puzzle.playedSan").isEqualTo("f5")
            .jsonPath("$.puzzle.foundInGame").isEqualTo(false)
            // 선언 순서로 정렬 (CHECKMATE 가 FORK 보다 앞)
            .jsonPath("$.puzzle.themes.length()").isEqualTo(2)
            .jsonPath("$.puzzle.themes[0]").isEqualTo("CHECKMATE")
            .jsonPath("$.puzzle.themes[1]").isEqualTo("FORK")
            .jsonPath("$.puzzle.moveIndex").isEqualTo(43)
            .jsonPath("$.puzzle.moveNumber").isEqualTo(22)
            // 퍼즐 순간까지의 게임 수순 (moveIndex 앞까지)
            .jsonPath("$.puzzle.history.length()").isEqualTo(3)
            .jsonPath("$.puzzle.history[2]").isEqualTo("Rg2")
            .jsonPath("$.puzzle.game.id").isEqualTo("351049825678000128")
            .jsonPath("$.puzzle.game.opponent.name").isEqualTo("opp")
            .jsonPath("$.puzzle.game.opponent.rating").isEqualTo(1600)
            .jsonPath("$.puzzle.game.timeCategory").isEqualTo("RAPID")
    }

    @Test
    fun `GET random 의 exclude 를 유스케이스에 넘긴다`() {
        webTestClient.get()
            .uri("/api/puzzles/random?exclude=7")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.puzzle.id").isEqualTo("8")
    }

    @Test
    fun `퍼즐이 없으면 puzzle 은 null 이고 200`() {
        webTestClient.get()
            .uri("/api/puzzles/random?exclude=999")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.puzzle").doesNotExist()
            .jsonPath("$.totalCount").isEqualTo(3)
    }

    @Test
    fun `GET random 의 theme 으로 그 테마 퍼즐과 테마 퍼즐 수를 돌려준다 (대소문자 무관)`() {
        webTestClient.get()
            .uri("/api/puzzles/random?theme=skewer")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.puzzle.id").isEqualTo("9")
            .jsonPath("$.totalCount").isEqualTo(1)
    }

    @Test
    fun `알 수 없는 theme 은 400`() {
        webTestClient.get()
            .uri("/api/puzzles/random?theme=NOPE")
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `GET themes 는 전체 수와 모든 테마의 수를 선언 순서로 돌려준다`() {
        webTestClient.get()
            .uri("/api/puzzles/themes")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalCount").isEqualTo(3)
            .jsonPath("$.themes.length()").isEqualTo(PuzzleTheme.entries.size)
            .jsonPath("$.themes[0].theme").isEqualTo("CHECKMATE")
            .jsonPath("$.themes[0].count").isEqualTo(2)
            .jsonPath("$.themes[4].theme").isEqualTo("FORK")
            .jsonPath("$.themes[4].count").isEqualTo(0)
    }

    @Test
    fun `방문자 ID 를 보내면 그 방문자가 푼 퍼즐을 빼고, 남은 수를 돌려준다`() {
        webTestClient.get()
            .uri("/api/puzzles/random")
            .header(PuzzleController.VISITOR_HEADER, VISITOR)
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.puzzle.id").isEqualTo("10")
            .jsonPath("$.totalCount").isEqualTo(3)
            .jsonPath("$.remainingCount").isEqualTo(1)
    }

    @Test
    fun `includeSolved 면 푼 퍼즐도 낸다 (남은 수는 그대로)`() {
        webTestClient.get()
            .uri("/api/puzzles/random?includeSolved=true")
            .header(PuzzleController.VISITOR_HEADER, VISITOR)
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.puzzle.id").isEqualTo("7")
            .jsonPath("$.remainingCount").isEqualTo(1)
    }

    @Test
    fun `잘못된 방문자 ID 는 400`() {
        webTestClient.get()
            .uri("/api/puzzles/random")
            .header(PuzzleController.VISITOR_HEADER, "not-a-uuid")
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `GET themes 에 방문자 ID 를 보내면 테마별 남은 수도 돌려준다`() {
        webTestClient.get()
            .uri("/api/puzzles/themes")
            .header(PuzzleController.VISITOR_HEADER, VISITOR)
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalCount").isEqualTo(3)
            .jsonPath("$.remainingCount").isEqualTo(1)
            .jsonPath("$.themes[0].count").isEqualTo(2)
            .jsonPath("$.themes[0].remaining").isEqualTo(0)
    }

    @Test
    fun `전술 퍼즐 응답에는 종류가 TACTIC 이고 내 실수 전용 필드는 비어 있다`() {
        webTestClient.get()
            .uri("/api/puzzles/random")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.puzzle.mode").isEqualTo("TACTIC")
            .jsonPath("$.puzzle.playedClassification").doesNotExist()
            .jsonPath("$.puzzle.phase").doesNotExist()
            .jsonPath("$.puzzle.goodMoves.length()").isEqualTo(0)
            .jsonPath("$.puzzle.bestLine.length()").isEqualTo(0)
            .jsonPath("$.puzzle.answerEval").doesNotExist()
    }

    @Test
    fun `GET random 의 mode=MISTAKE 와 분류·단계로 내 실수 퍼즐과 그 수를 돌려준다 (대소문자 무관)`() {
        webTestClient.get()
            .uri("/api/puzzles/random?mode=mistake&classification=BLUNDER&phase=endgame")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalCount").isEqualTo(2)
            .jsonPath("$.remainingCount").isEqualTo(2)
            .jsonPath("$.puzzle.id").isEqualTo("11")
            .jsonPath("$.puzzle.mode").isEqualTo("MISTAKE")
            .jsonPath("$.puzzle.opponentClassification").doesNotExist()
            .jsonPath("$.puzzle.playedClassification").isEqualTo("blunder")
            .jsonPath("$.puzzle.phase").isEqualTo("ENDGAME")
            .jsonPath("$.puzzle.solution[0]").isEqualTo("e6f5")
            .jsonPath("$.puzzle.goodMoves.length()").isEqualTo(1)
            .jsonPath("$.puzzle.goodMoves[0]").isEqualTo("f7f6")
            .jsonPath("$.puzzle.bestLine.length()").isEqualTo(3)
            .jsonPath("$.puzzle.answerEval.cp").isEqualTo(-363)
            .jsonPath("$.puzzle.themes.length()").isEqualTo(0)
    }

    @Test
    fun `알 수 없는 종류·분류·단계는 400`() {
        listOf(
            "/api/puzzles/random?mode=NOPE",
            "/api/puzzles/random?mode=MISTAKE&classification=inaccuracy",
            "/api/puzzles/random?mode=MISTAKE&phase=NOPE",
        ).forEach { uri ->
            webTestClient.get().uri(uri).exchange().expectStatus().isBadRequest
        }
    }

    @Test
    fun `종류에 맞지 않는 필터는 400 — 전술에 분류·단계, 내 실수에 테마`() {
        listOf(
            "/api/puzzles/random?classification=blunder",
            "/api/puzzles/random?mode=TACTIC&phase=ENDGAME",
            "/api/puzzles/random?mode=MISTAKE&theme=FORK",
        ).forEach { uri ->
            webTestClient.get().uri(uri).exchange().expectStatus().isBadRequest
        }
    }

    @Test
    fun `GET mistake-counts 는 전체·분류별·단계별 수와 남은 수를 돌려준다`() {
        webTestClient.get()
            .uri("/api/puzzles/mistake-counts")
            .header(PuzzleController.VISITOR_HEADER, VISITOR)
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.totalCount").isEqualTo(3)
            .jsonPath("$.remainingCount").isEqualTo(2)
            .jsonPath("$.classifications.length()").isEqualTo(2)
            .jsonPath("$.classifications[0].classification").isEqualTo("blunder")
            .jsonPath("$.classifications[0].count").isEqualTo(2)
            .jsonPath("$.classifications[0].remaining").isEqualTo(1)
            .jsonPath("$.classifications[1].classification").isEqualTo("mistake")
            .jsonPath("$.phases.length()").isEqualTo(3)
            .jsonPath("$.phases[0].phase").isEqualTo("OPENING")
            .jsonPath("$.phases[0].count").isEqualTo(0)
            .jsonPath("$.phases[2].phase").isEqualTo("ENDGAME")
            .jsonPath("$.phases[2].remaining").isEqualTo(1)
    }

    @Test
    fun `POST attempts 는 결과를 기록하고 204`() {
        webTestClient.post()
            .uri("/api/puzzles/7/attempts")
            .header(PuzzleController.VISITOR_HEADER, VISITOR)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("outcome" to "failed", "hintUsed" to true))
            .exchange()
            .expectStatus().isNoContent

        coVerify(exactly = 1) {
            recordPuzzleAttemptUseCase.record(
                match {
                    it.puzzleId == 7L && it.visitorId == VisitorId.parse(VISITOR) &&
                        it.outcome == PuzzleOutcome.FAILED && it.hintUsed
                },
            )
        }
    }

    @Test
    fun `POST attempts 에 방문자 ID 가 없으면 400`() {
        webTestClient.post()
            .uri("/api/puzzles/7/attempts")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("outcome" to "SOLVED", "hintUsed" to false))
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `POST attempts 의 알 수 없는 결과는 400`() {
        webTestClient.post()
            .uri("/api/puzzles/7/attempts")
            .header(PuzzleController.VISITOR_HEADER, VISITOR)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("outcome" to "WON", "hintUsed" to false))
            .exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `POST attempts 의 없는 퍼즐은 404`() {
        webTestClient.post()
            .uri("/api/puzzles/404/attempts")
            .header(PuzzleController.VISITOR_HEADER, VISITOR)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(mapOf("outcome" to "SOLVED", "hintUsed" to false))
            .exchange()
            .expectStatus().isNotFound
    }

    @TestConfiguration
    class TestConfig {
        private val game = Game(
            id = 351049825678000128L,
            source = GameSource.LICHESS,
            sourceGameId = "src",
            ownerUsername = "me",
            players = Players(white = Player("opp", 1600), black = Player("me", 1500)),
            moves = listOf(
                Move(1, Color.WHITE, "e4", "fen1", null, null),
                Move(1, Color.BLACK, "e5", "fen2", null, null),
                Move(2, Color.WHITE, "Rg2", "fen3", null, null),
            ),
            result = GameResult.BLACK_WIN,
            timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
            opening = null,
            pgn = "",
            playedAt = Instant.parse("2026-11-01T12:00:00Z"),
            importedAt = Instant.parse("2026-11-01T13:00:00Z"),
        )

        private fun puzzle(id: Long) = Puzzle(
            id = id,
            gameId = 351049825678000128L,
            moveIndex = 43,
            color = Color.BLACK,
            fen = "fen",
            lastMove = "g1g2",
            lastMoveSan = "Rg2",
            opponentClassification = "blunder",
            solution = listOf("h3h2", "g2h2", "e7h4"),
            playedSan = "f5",
            foundInGame = false,
            themes = setOf(PuzzleTheme.FORK, PuzzleTheme.CHECKMATE),
            createdAt = Instant.parse("2026-12-07T00:00:00Z"),
        )

        private fun mistakePuzzle(id: Long) = Puzzle(
            id = id,
            gameId = 351049825678000128L,
            mode = PuzzleMode.MISTAKE,
            moveIndex = 2,
            color = Color.WHITE,
            fen = "fen",
            lastMove = "e7e5",
            lastMoveSan = "e5",
            opponentClassification = null,
            solution = listOf("e6f5"),
            playedSan = "Rg2",
            foundInGame = false,
            playedClassification = "blunder",
            phase = GamePhase.ENDGAME,
            candidates = listOf(
                MistakeCandidate("e6f5", EvalScore(cp = -363), CandidateGrade.BEST),
                MistakeCandidate("f7f6", EvalScore(cp = -130), CandidateGrade.GOOD),
                MistakeCandidate("b4d6", EvalScore(mate = 7), CandidateGrade.BAD),
            ),
            bestLine = listOf("e6f5", "f1e2", "f5e4"),
            createdAt = Instant.parse("2026-12-24T00:00:00Z"),
        )

        @Bean
        @Primary
        fun getPuzzleUseCase(): GetPuzzleUseCase = mockk<GetPuzzleUseCase>().apply {
            val visitor = VisitorId.parse(VISITOR)
            val mistakeScope = PuzzleScope(mode = PuzzleMode.MISTAKE, classification = "blunder", phase = GamePhase.ENDGAME)
            coEvery { getRandom(PuzzleFilter(scope = mistakeScope)) } returns PuzzleWithGame(mistakePuzzle(11L), game)
            coEvery { count(mistakeScope, null) } returns PuzzleCount(total = 2, remaining = 2)
            coEvery { countMistakes(visitor) } returns MistakePuzzleCounts(
                total = PuzzleCount(total = 3, remaining = 2),
                byClassification = mapOf("blunder" to PuzzleCount(2, 1), "mistake" to PuzzleCount(1, 1)),
                byPhase = mapOf(
                    GamePhase.OPENING to PuzzleCount(0, 0),
                    GamePhase.MIDDLEGAME to PuzzleCount(2, 1),
                    GamePhase.ENDGAME to PuzzleCount(1, 1),
                ),
            )
            coEvery { getRandom(PuzzleFilter()) } returns PuzzleWithGame(puzzle(7L), game)
            coEvery { getRandom(PuzzleFilter(excludeId = 7L)) } returns PuzzleWithGame(puzzle(8L), game)
            coEvery { getRandom(PuzzleFilter(excludeId = 999L)) } returns null
            coEvery { getRandom(PuzzleFilter(scope = PuzzleScope(theme = PuzzleTheme.SKEWER))) } returns PuzzleWithGame(puzzle(9L), game)
            coEvery { getRandom(PuzzleFilter(unsolvedBy = visitor)) } returns PuzzleWithGame(puzzle(10L), game)
            coEvery { count(PuzzleScope(), null) } returns PuzzleCount(total = 3, remaining = 3)
            coEvery { count(PuzzleScope(theme = PuzzleTheme.SKEWER), null) } returns PuzzleCount(total = 1, remaining = 1)
            coEvery { count(PuzzleScope(), visitor) } returns PuzzleCount(total = 3, remaining = 1)
            coEvery { countByTheme(null) } returns PuzzleTheme.entries.associateWith {
                if (it == PuzzleTheme.CHECKMATE) PuzzleCount(2, 2) else PuzzleCount(0, 0)
            }
            coEvery { countByTheme(visitor) } returns PuzzleTheme.entries.associateWith {
                if (it == PuzzleTheme.CHECKMATE) PuzzleCount(2, 0) else PuzzleCount(0, 0)
            }
        }

        @Bean
        @Primary
        fun recordPuzzleAttemptUseCase(): RecordPuzzleAttemptUseCase = mockk<RecordPuzzleAttemptUseCase>().apply {
            coEvery { record(any()) } returns Unit
            coEvery { record(match { it.puzzleId == 404L }) } throws PuzzleNotFoundException(404L)
        }
    }
}
