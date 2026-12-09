package org.raonpark.chessriend.game.adapter.out.persistence

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.extensions.ApplyExtension
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.extensions.spring.SpringExtension
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.toList
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.shared.exception.DuplicateFolderNameException
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SpringBootTest
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
class FolderPersistenceAdapterTest(
    folders: FolderPersistenceAdapter,
    games: GamePersistenceAdapter,
) : DescribeSpec({

    // DB 공유 → 테스트마다 고유 이름/ID 사용
    val tag = UUID.randomUUID().toString().take(6)

    suspend fun newGame(suffix: String): Game = games.save(
        Game(
            id = null,
            source = GameSource.LICHESS,
            sourceGameId = "fd-$tag-$suffix",
            ownerUsername = "alice",
            players = Players(Player("alice", 1500), Player("bob", 1500)),
            moves = listOf(Move(1, Color.WHITE, "e4", "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", 1.seconds, null)),
            result = GameResult.WHITE_WIN,
            timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
            opening = null,
            pgn = "1. e4 1-0",
            playedAt = Instant.parse("2026-10-01T00:00:00Z"),
            importedAt = Instant.now(),
        ),
    )

    describe("폴더 만들기") {
        it("폴더를 만들고 ID로 조회한다") {
            val created = folders.insert(Folder.named("연구 $tag"))
            created.id.shouldNotBeNull()
            folders.findById(created.id!!) shouldBe created
        }

        it("이름 중복 여부 (자기 자신은 제외 가능)") {
            val f = folders.insert(Folder.named("중복 $tag"))
            folders.existsByName("중복 $tag", null) shouldBe true
            folders.existsByName("중복 $tag", f.id) shouldBe false
            folders.existsByName("없는 $tag", null) shouldBe false
        }

        it("DB 유니크 제약 위반은 DuplicateFolderNameException으로 바뀐다") {
            folders.insert(Folder.named("동시 $tag"))
            shouldThrow<DuplicateFolderNameException> { folders.insert(Folder.named("동시 $tag")) }
        }
    }

    describe("폴더와 게임 연결") {
        it("게임 넣기는 중복·없는 게임을 무시하고, 폴더별 게임 수를 센다") {
            val f = folders.insert(Folder.named("수 $tag"))
            val g1 = newGame("1")
            val g2 = newGame("2")

            folders.addGames(f.id!!, listOf(g1.id!!, g2.id!!, 999_999_999L))
            folders.addGames(f.id!!, listOf(g1.id!!)) // 이미 있는 게임

            folders.findAllWithCounts().single { it.folder.id == f.id }.gameCount shouldBe 2L

            folders.removeGames(f.id!!, listOf(g1.id!!))
            folders.findAllWithCounts().single { it.folder.id == f.id }.gameCount shouldBe 1L
        }

        it("게임별 소속 폴더를 한 번에 조회한다 (여러 폴더에 속할 수 있음)") {
            val a = folders.insert(Folder.named("A $tag"))
            val b = folders.insert(Folder.named("B $tag"))
            val g = newGame("multi")
            val other = newGame("none")
            folders.addGames(a.id!!, listOf(g.id!!))
            folders.addGames(b.id!!, listOf(g.id!!))

            val result = folders.findFoldersByGameIds(listOf(g.id!!, other.id!!))

            result.getValue(g.id!!).map { it.name }.toSet() shouldBe setOf("A $tag", "B $tag")
            result[other.id!!].shouldBeNull()
        }

        it("게임 목록을 폴더로 거른다") {
            val f = folders.insert(Folder.named("필터 $tag"))
            val inFolder = newGame("in")
            newGame("out")
            folders.addGames(f.id!!, listOf(inFolder.id!!))

            val criteria = GameSearchCriteria(folderId = f.id)
            games.findAll(0, 100, criteria).toList().map { it.id } shouldBe listOf(inFolder.id)
            games.count(criteria) shouldBe 1L
        }
    }

    describe("이름 바꾸기·삭제") {
        it("이름을 바꾸고, 삭제하면 게임은 남고 연결만 사라진다") {
            val f = folders.insert(Folder.named("삭제 $tag"))
            val g = newGame("keep")
            folders.addGames(f.id!!, listOf(g.id!!))

            folders.rename(f.id!!, "바뀐 $tag")
            folders.findById(f.id!!)?.name shouldBe "바뀐 $tag"

            folders.delete(f.id!!)
            folders.findById(f.id!!).shouldBeNull()
            games.findById(g.id!!).shouldNotBeNull()
            folders.findFoldersByGameIds(listOf(g.id!!))[g.id!!].shouldBeNull()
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
