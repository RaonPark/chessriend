package org.raonpark.chessriend.game.application

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.port.out.GameRepository
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class OpeningReclassificationWorkerTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>(relaxUnitFun = true)
    val openingClassifier = mockk<OpeningClassifier>()
    val worker = OpeningReclassificationWorker(gameRepository, openingClassifier, reclassifyOnStartup = false)

    fun game(id: Long, opening: Opening?) = Game(
        id = id,
        source = GameSource.CHESS_COM,
        sourceGameId = "g$id",
        ownerUsername = "me",
        players = Players(Player("me", 1500), Player("you", 1500)),
        moves = listOf(Move(1, Color.WHITE, "e4", "", null, null)),
        result = GameResult.WHITE_WIN,
        timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
        opening = opening,
        pgn = "1. e4 1-0",
        playedAt = Instant.parse("2026-12-01T00:00:00Z"),
        importedAt = Instant.parse("2026-12-01T00:00:00Z"),
    )

    val chessComName = Opening(eco = null, name = "Kings Pawn Opening")
    val bookName = Opening(eco = "B00", name = "King's Pawn Game")

    beforeTest { clearMocks(gameRepository, openingClassifier) }

    describe("reclassifyAll") {
        it("판정이 달라진 게임만 오프닝을 고친다") {
            val old = game(1, chessComName)
            val already = game(2, bookName)
            every { gameRepository.findAll(0, 200, GameSearchCriteria()) } returns flowOf(old, already)
            every { openingClassifier.classify(any<List<Move>>(), any()) } returns bookName

            worker.reclassifyAll() shouldBe 1

            coVerify(exactly = 1) { gameRepository.updateOpening(1, bookName) }
            coVerify(exactly = 0) { gameRepository.updateOpening(2, any()) }
        }

        it("페이지를 끝까지 넘긴다 (한 페이지가 가득 차면 다음 페이지를 본다)") {
            val firstPage = (1L..200L).map { game(it, bookName) }
            val last = game(201, chessComName)
            every { gameRepository.findAll(0, 200, GameSearchCriteria()) } returns flowOf(*firstPage.toTypedArray())
            every { gameRepository.findAll(200, 200, GameSearchCriteria()) } returns flowOf(last)
            every { openingClassifier.classify(any<List<Move>>(), any()) } returns bookName

            worker.reclassifyAll() shouldBe 1

            coVerify(exactly = 1) { gameRepository.updateOpening(201, bookName) }
        }

        it("게임이 없으면 아무것도 고치지 않는다") {
            every { gameRepository.findAll(0, 200, GameSearchCriteria()) } returns flowOf()

            worker.reclassifyAll() shouldBe 0

            coVerify(exactly = 0) { gameRepository.updateOpening(any(), any()) }
        }
    }
})
