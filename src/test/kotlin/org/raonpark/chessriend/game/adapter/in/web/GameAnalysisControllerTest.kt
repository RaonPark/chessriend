package org.raonpark.chessriend.game.adapter.`in`.web

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.MoveEvaluationData
import org.raonpark.chessriend.game.domain.analysis.AnalysisAvailability
import org.raonpark.chessriend.game.domain.analysis.AnalysisBlockReason
import org.raonpark.chessriend.game.domain.analysis.AnalysisProgress
import org.raonpark.chessriend.game.port.`in`.GetGameAnalysisUseCase
import org.raonpark.chessriend.game.port.`in`.RunGameAnalysisUseCase
import org.raonpark.chessriend.shared.exception.AnalysisLimitExceededException
import org.raonpark.chessriend.shared.exception.GameAnalysisNotFoundException
import org.raonpark.chessriend.shared.exception.GameNotFoundException
import org.raonpark.chessriend.support.LoggedInWebTestClientConfig
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.WebTestClient
import org.testcontainers.postgresql.PostgreSQLContainer

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Import(GameAnalysisControllerTest.TestConfig::class, LoggedInWebTestClientConfig::class)
class GameAnalysisControllerTest {

    companion object {
        private const val VISITOR = "0b9f3c1e-7f0a-4c43-9d53-1d7f6b1f9a10"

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
    fun `GET 분석을 조회하고 200을 반환한다`() {
        webTestClient.get()
            .uri("/api/games/1/analysis")
            .exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.depth").isEqualTo(18)
            .jsonPath("$.evaluations[1].classification").isEqualTo("blunder")
            .jsonPath("$.evaluations[1].evalAfter.mate").isEqualTo(3)
    }

    @Test
    fun `GET 분석이 없으면 404를 반환한다`() {
        webTestClient.get()
            .uri("/api/games/999/analysis")
            .exchange()
            .expectStatus().isNotFound
    }

    @Test
    fun `분석 저장 API 는 없다`() {
        webTestClient.post()
            .uri("/api/games/1/analysis")
            .header("Content-Type", "application/json")
            .bodyValue("""{"depth":18,"analyzedAt":"2026-05-24T10:00:00Z","evaluations":[]}""")
            .exchange()
            .expectStatus().value { status -> assertTrue(status >= 400) { "status=$status" } }
    }

    @Test
    fun `분석을 실행하면 진행률과 결과를 SSE 로 보낸다`() {
        val body = webTestClient.get()
            .uri("/api/games/1/analysis/run?visitorId=$VISITOR")
            .exchange()
            .expectStatus().isOk
            .expectBody(String::class.java)
            .returnResult().responseBody.orEmpty()

        assertTrue(body.contains("event:progress") && body.contains("event:complete")) { body }
    }

    @Test
    fun `분석 한도를 넘으면 스트림을 열지 않고 429 와 Retry-After 헤더를 돌려준다`() {
        webTestClient.get()
            .uri("/api/games/2/analysis/run?visitorId=$VISITOR")
            .accept(MediaType.TEXT_EVENT_STREAM)
            .exchange()
            .expectStatus().isEqualTo(429)
            .expectHeader().valueEquals("Retry-After", "5")
    }

    @Test
    fun `방문자 ID 가 없거나 형식이 틀리면 분석 실행과 상태 조회 모두 400`() {
        webTestClient.get().uri("/api/games/1/analysis/run").exchange().expectStatus().isBadRequest
        webTestClient.get().uri("/api/games/1/analysis/run?visitorId=nope").exchange().expectStatus().isBadRequest
        webTestClient.get().uri("/api/games/1/analysis/run/status").exchange().expectStatus().isBadRequest
        webTestClient.get().uri("/api/games/1/analysis/run/status").header("X-Visitor-Id", "nope").exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `분석을 시작할 수 있으면 blockedBy 가 null 이다`() {
        webTestClient.get().uri("/api/games/1/analysis/run/status").header("X-Visitor-Id", VISITOR).exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.blockedBy").isEqualTo(null)
    }

    @Test
    fun `다른 게임을 분석하고 있으면 상태가 CONCURRENT_LIMIT 이다`() {
        webTestClient.get().uri("/api/games/2/analysis/run/status").header("X-Visitor-Id", VISITOR).exchange()
            .expectStatus().isOk
            .expectBody()
            .jsonPath("$.blockedBy").isEqualTo("CONCURRENT_LIMIT")
    }

    @Test
    fun `없는 게임의 상태는 404`() {
        webTestClient.get().uri("/api/games/999/analysis/run/status").header("X-Visitor-Id", VISITOR).exchange()
            .expectStatus().isNotFound
    }

    @TestConfiguration
    class TestConfig {
        private val sample = GameAnalysisData(
            evaluations = listOf(
                MoveEvaluationData(0, EvalScore(20, null), EvalScore(15, null), 5, null),
                MoveEvaluationData(1, EvalScore(15, null), EvalScore(null, 3), 0, "blunder"),
            ),
            depth = 18,
            analyzedAt = "2026-05-24T10:00:00Z",
        )

        @Bean
        @Primary
        fun runGameAnalysisUseCase(): RunGameAnalysisUseCase = mockk<RunGameAnalysisUseCase>().apply {
            every { runAnalysis(1L, any()) } returns
                flowOf(AnalysisProgress.Progress(1, 2), AnalysisProgress.Completed(sample))
            every { runAnalysis(2L, any()) } returns
                flow { throw AnalysisLimitExceededException("CONCURRENT_LIMIT", retryAfterSeconds = 5) }
            coEvery { getAvailability(1L, any()) } returns AnalysisAvailability(blockedBy = null)
            coEvery { getAvailability(2L, any()) } returns AnalysisAvailability(AnalysisBlockReason.CONCURRENT_LIMIT)
            coEvery { getAvailability(999L, any()) } throws GameNotFoundException(999L)
        }

        @Bean
        @Primary
        fun getGameAnalysisUseCase(): GetGameAnalysisUseCase = mockk<GetGameAnalysisUseCase>().apply {
            coEvery { getAnalysis(1L) } returns sample
            coEvery { getAnalysis(999L) } throws GameAnalysisNotFoundException(999L)
            coEvery { findAnalysis(any()) } returns null
        }
    }
}
