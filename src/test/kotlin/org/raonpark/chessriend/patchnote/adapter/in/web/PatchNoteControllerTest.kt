package org.raonpark.chessriend.patchnote.adapter.`in`.web

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.domain.PatchVersion
import org.raonpark.chessriend.patchnote.port.`in`.GetPatchNotesUseCase
import org.raonpark.chessriend.shared.exception.PatchNoteNotFoundException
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
import java.time.LocalDate

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
@Import(PatchNoteControllerTest.TestConfig::class)
class PatchNoteControllerTest(
    webTestClient: WebTestClient,
    useCase: GetPatchNotesUseCase,
) : DescribeSpec({

    fun note(version: String, title: String) = PatchNote(
        version = PatchVersion.parse(version),
        date = LocalDate.of(2026, 12, 12),
        title = title,
        summary = "$title 예고",
        content = "## ⚖️ 주요 변경 사항\n\n- `[분석]` 바꿨어요.",
    )

    beforeEach { clearMocks(useCase) }

    describe("GET /api/patch-notes") {
        it("유스케이스 순서(최신부터) 그대로 본문 없이 돌려준다") {
            every { useCase.getAll() } returns listOf(note("1.2.1", "탁월수 판정"), note("1.2.0", "오프닝 바리에이션별 보기"))

            webTestClient.get().uri("/api/patch-notes").exchange()
                .expectStatus().isOk
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].version").isEqualTo("1.2.1")
                .jsonPath("$[0].type").isEqualTo("PATCH")
                .jsonPath("$[0].date").isEqualTo("2026-12-12")
                .jsonPath("$[0].title").isEqualTo("탁월수 판정")
                .jsonPath("$[0].summary").isEqualTo("탁월수 판정 예고")
                .jsonPath("$[0].content").doesNotExist()
                .jsonPath("$[1].type").isEqualTo("MINOR")
        }

        it("글이 없으면 빈 배열") {
            every { useCase.getAll() } returns emptyList()

            webTestClient.get().uri("/api/patch-notes").exchange()
                .expectStatus().isOk
                .expectBody().json("[]")
        }
    }

    describe("GET /api/patch-notes/{version}") {
        it("점이 든 버전을 그대로 받아(확장자로 잘리지 않음) 본문까지 돌려준다") {
            every { useCase.get(PatchVersion(1, 2, 0)) } returns note("1.2.0", "오프닝 바리에이션별 보기")

            webTestClient.get().uri("/api/patch-notes/1.2.0").exchange()
                .expectStatus().isOk
                .expectBody()
                .jsonPath("$.version").isEqualTo("1.2.0")
                .jsonPath("$.type").isEqualTo("MINOR")
                .jsonPath("$.title").isEqualTo("오프닝 바리에이션별 보기")
                .jsonPath("$.content").isEqualTo("## ⚖️ 주요 변경 사항\n\n- `[분석]` 바꿨어요.")

            verify(exactly = 1) { useCase.get(PatchVersion(1, 2, 0)) }
        }

        it("없는 버전이면 404") {
            every { useCase.get(PatchVersion(1, 9, 0)) } throws PatchNoteNotFoundException("1.9.0")

            webTestClient.get().uri("/api/patch-notes/1.9.0").exchange()
                .expectStatus().isNotFound
        }

        it("버전 형식이 아니면 유스케이스를 부르지 않고 400") {
            webTestClient.get().uri("/api/patch-notes/1.2").exchange()
                .expectStatus().isBadRequest

            verify(exactly = 0) { useCase.get(any()) }
        }
    }
}) {
    @TestConfiguration
    class TestConfig {
        @Bean
        @Primary
        fun getPatchNotesUseCase(): GetPatchNotesUseCase = mockk()
    }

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
            registry.add("spring.datasource.url") { postgres.jdbcUrl }
            registry.add("spring.datasource.username") { postgres.username }
            registry.add("spring.datasource.password") { postgres.password }
            registry.add("spring.flyway.url") { postgres.jdbcUrl }
            registry.add("spring.flyway.user") { postgres.username }
            registry.add("spring.flyway.password") { postgres.password }
        }
    }
}
