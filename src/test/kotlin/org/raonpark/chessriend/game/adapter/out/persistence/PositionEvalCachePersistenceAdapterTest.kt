package org.raonpark.chessriend.game.adapter.out.persistence

import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

@SpringBootTest
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
class PositionEvalCachePersistenceAdapterTest(
    adapter: PositionEvalCachePersistenceAdapter,
) : DescribeSpec({

    val tag = UUID.randomUUID().toString().take(6)

    describe("PositionEvalCachePersistenceAdapter") {
        it("포지션 평가를 저장하고 같은 키로 조회한다") {
            val key = PositionEvalKey(fenKey = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq $tag", depth = 18, multiPv = 2)
            val eval = PositionEval(best = EvalScore(32, null), secondBest = EvalScore(12, null), bestMove = "e7e5")

            adapter.findByKey(key).shouldBeNull()
            adapter.upsert(key, eval)
            adapter.findByKey(key) shouldBe eval
        }

        it("같은 복합키로 다시 저장하면 충돌 없이 평가가 갱신된다 (ON CONFLICT DO UPDATE)") {
            val key = PositionEvalKey(fenKey = "8/8/8/8/8/8/4K3/4k2Q w - $tag", depth = 18, multiPv = 2)
            val first = PositionEval(best = EvalScore(null, 3), secondBest = EvalScore(900, null), bestMove = "h1h2")
            val updated = PositionEval(best = EvalScore(null, 2), secondBest = EvalScore(950, null), bestMove = "h1a1")

            adapter.upsert(key, first)
            adapter.upsert(key, updated)
            adapter.findByKey(key) shouldBe updated
        }
    }
}) {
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
