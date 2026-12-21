package org.raonpark.chessriend.game.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.exception.GameNotFoundException
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class GetGameServiceTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>()
    val chessRules = mockk<ChessRules>()
    val service = GetGameService(gameRepository, chessRules)

    fun createGame(id: Long, sourceGameId: String, timeCategory: TimeCategory = TimeCategory.RAPID) = Game(
        id = id,
        source = GameSource.LICHESS,
        sourceGameId = sourceGameId,
        ownerUsername = "testuser",
        players = Players(Player("White", 1500), Player("Black", 1500)),
        moves = listOf(Move(1, Color.WHITE, "e4", "fen", 3.seconds, null)),
        result = GameResult.WHITE_WIN,
        timeControl = TimeControl(10.minutes, 0.seconds, timeCategory),
        opening = null,
        pgn = "1. e4 1-0",
        playedAt = Instant.now(),
        importedAt = Instant.now(),
    )

    describe("getGame") {
        it("ID로 게임을 조회한다") {
            val game = createGame(1L, "game1")
            coEvery { gameRepository.findById(1L) } returns game

            val result = service.getGame(1L)

            result.id shouldBe 1L
            result.sourceGameId shouldBe "game1"
        }

        it("존재하지 않는 게임은 GameNotFoundException을 던진다") {
            coEvery { gameRepository.findById(999L) } returns null

            shouldThrow<GameNotFoundException> {
                service.getGame(999L)
            }
        }
    }

    describe("getGames") {
        it("페이지네이션으로 게임 목록을 조회한다") {
            val games = listOf(createGame(1L, "g1"), createGame(2L, "g2"))
            coEvery { gameRepository.findAll(0, 20, GameSearchCriteria()) } returns flowOf(*games.toTypedArray())
            coEvery { gameRepository.count(GameSearchCriteria()) } returns 2L

            val result = service.getGames(0, 20, GameSearchCriteria())

            result.content.size shouldBe 2
            result.page shouldBe 0
            result.size shouldBe 20
            result.totalElements shouldBe 2L
            result.totalPages shouldBe 1
            result.hasNext shouldBe false
            result.hasPrevious shouldBe false
        }

        it("source 필터로 조회한다") {
            val game = createGame(1L, "g1")
            coEvery { gameRepository.findAll(0, 10, GameSearchCriteria(source = GameSource.LICHESS)) } returns flowOf(game)
            coEvery { gameRepository.count(GameSearchCriteria(source = GameSource.LICHESS)) } returns 1L

            val result = service.getGames(0, 10, GameSearchCriteria(source = GameSource.LICHESS))

            result.content.size shouldBe 1
            result.totalElements shouldBe 1L
        }

        it("두 번째 페이지를 조회한다") {
            val game = createGame(3L, "g3")
            coEvery { gameRepository.findAll(20, 20, GameSearchCriteria()) } returns flowOf(game)
            coEvery { gameRepository.count(GameSearchCriteria()) } returns 41L

            val result = service.getGames(1, 20, GameSearchCriteria())

            result.content.size shouldBe 1
            result.page shouldBe 1
            result.totalPages shouldBe 3
            result.hasNext shouldBe true
            result.hasPrevious shouldBe true
        }

        it("결과가 없으면 빈 목록을 반환한다") {
            coEvery { gameRepository.findAll(0, 20, GameSearchCriteria()) } returns flowOf()
            coEvery { gameRepository.count(GameSearchCriteria()) } returns 0L

            val result = service.getGames(0, 20, GameSearchCriteria())

            result.content.size shouldBe 0
            result.totalElements shouldBe 0L
            result.totalPages shouldBe 0
        }
    }

    describe("finalFenOf") {
        val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val afterE4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"

        it("마지막 수에 FEN이 저장돼 있으면 그대로 쓴다 (PGN으로 만든 게임)") {
            val game = createGame(1L, "pgn").copy(moves = listOf(Move(1, Color.WHITE, "e4", afterE4, null, null)))

            service.finalFenOf(game) shouldBe afterE4
            verify(exactly = 0) { chessRules.reconstructFens(any()) }
        }

        it("FEN이 비어 있으면 수순을 다시 둬서 구한다 (lichess·chess.com에서 가져온 게임)") {
            val game = createGame(2L, "lichess").copy(moves = listOf(Move(1, Color.WHITE, "e4", "", null, null)))
            every { chessRules.reconstructFens(listOf("e4")) } returns listOf(start, afterE4)

            service.finalFenOf(game) shouldBe afterE4
        }

        it("수가 없으면 시작 장면") {
            every { chessRules.reconstructFens(emptyList()) } returns listOf(start)

            service.finalFenOf(createGame(3L, "empty").copy(moves = emptyList())) shouldBe start
        }
    }

    describe("getOpeningGroups") {
        it("저장소의 오프닝 이름별 게임 수를 패밀리 → 변화로 묶어 돌려준다") {
            coEvery { gameRepository.countByOpening() } returns listOf(
                OpeningCount("Sicilian Defense: Open", 2),
                OpeningCount("Ruy Lopez: Exchange Variation", 1),
                OpeningCount("Sicilian Defense", 1),
            )

            service.getOpeningGroups() shouldBe listOf(
                OpeningFamilyCount("Sicilian Defense", 3, listOf(OpeningVariationCount("Open", 2), OpeningVariationCount(null, 1))),
                OpeningFamilyCount("Ruy Lopez", 1, listOf(OpeningVariationCount("Exchange Variation", 1))),
            )
        }
    }

    describe("updateNote") {
        it("게임이 없으면 GameNotFoundException") {
            coEvery { gameRepository.findById(999L) } returns null
            shouldThrow<GameNotFoundException> { service.updateNote(999L, "애칭", null) }
        }

        it("정리된 애칭·메모를 저장하고 돌려준다") {
            coEvery { gameRepository.findById(1L) } returns createGame(1L, "note")
            coEvery { gameRepository.updateNote(1L, GameNote("역전승", "퀸 희생 복기")) } returns Unit

            service.updateNote(1L, " 역전승 ", "퀸 희생 복기") shouldBe GameNote("역전승", "퀸 희생 복기")
        }
    }
})
