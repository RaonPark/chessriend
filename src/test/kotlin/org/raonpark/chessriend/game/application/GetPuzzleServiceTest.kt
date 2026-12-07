package org.raonpark.chessriend.game.application

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.mockk
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameResult
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.Player
import org.raonpark.chessriend.game.domain.Players
import org.raonpark.chessriend.game.domain.TimeCategory
import org.raonpark.chessriend.game.domain.TimeControl
import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class GetPuzzleServiceTest : DescribeSpec({

    val puzzleRepository = mockk<PuzzleRepository>()
    val gameRepository = mockk<GameRepository>()
    val service = GetPuzzleService(puzzleRepository, gameRepository)

    val game = Game(
        id = 1L,
        source = GameSource.LICHESS,
        sourceGameId = "src",
        ownerUsername = "me",
        players = Players(Player("me", 1500), Player("opp", 1500)),
        moves = emptyList(),
        result = GameResult.WHITE_WIN,
        timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
        opening = null,
        pgn = "",
        playedAt = Instant.now(),
        importedAt = Instant.now(),
    )

    fun puzzle(id: Long) = Puzzle(
        id = id, gameId = 1L, moveIndex = 2, color = Color.WHITE, fen = "fen", lastMove = "f7f6", lastMoveSan = "f6",
        opponentClassification = "blunder", solution = listOf("d1h5"), playedSan = "d4", foundInGame = false,
        createdAt = Instant.now(),
    )

    beforeEach {
        clearAllMocks()
        coEvery { gameRepository.findById(1L) } returns game
    }

    val visitor = VisitorId.parse("3f2a8a3c-6a8e-4c43-9a0d-6f1d2a4b5c6d")

    describe("getRandom") {
        it("직전 퍼즐을 빼고 고른다") {
            coEvery { puzzleRepository.findRandom(PuzzleFilter(excludeId = 5L)) } returns puzzle(6L)

            service.getRandom(PuzzleFilter(excludeId = 5L)).shouldNotBeNull().puzzle.id shouldBe 6L
        }

        it("직전 퍼즐 하나뿐이면 그것을 다시 낸다") {
            coEvery { puzzleRepository.findRandom(PuzzleFilter(excludeId = 5L)) } returns null
            coEvery { puzzleRepository.findRandom(PuzzleFilter()) } returns puzzle(5L)

            service.getRandom(PuzzleFilter(excludeId = 5L)).shouldNotBeNull().puzzle.id shouldBe 5L
        }

        it("퍼즐이 없으면 null") {
            coEvery { puzzleRepository.findRandom(PuzzleFilter()) } returns null

            service.getRandom(PuzzleFilter()).shouldBeNull()
        }

        it("퍼즐과 출처 게임을 함께 돌려준다") {
            coEvery { puzzleRepository.findRandom(PuzzleFilter()) } returns puzzle(5L)

            service.getRandom(PuzzleFilter()).shouldNotBeNull().game shouldBe game
        }

        it("직전 퍼즐뿐이라 다시 고를 때도 테마·안 푼 퍼즐 조건은 유지한다") {
            val filter = PuzzleFilter(theme = PuzzleTheme.FORK, excludeId = 5L, unsolvedBy = visitor)
            coEvery { puzzleRepository.findRandom(filter) } returns null
            coEvery { puzzleRepository.findRandom(filter.copy(excludeId = null)) } returns puzzle(5L)

            service.getRandom(filter).shouldNotBeNull().puzzle.id shouldBe 5L
        }

        it("안 푼 퍼즐이 없으면 null — 푼 퍼즐로 대신하지 않는다") {
            val filter = PuzzleFilter(unsolvedBy = visitor)
            coEvery { puzzleRepository.findRandom(filter) } returns null

            service.getRandom(filter).shouldBeNull()
        }
    }

    describe("countByTheme") {
        it("모든 테마를 선언 순서로, 없는 테마는 0") {
            coEvery { puzzleRepository.countByTheme(visitor) } returns mapOf(
                PuzzleTheme.SKEWER to PuzzleCount(total = 2, remaining = 1),
                PuzzleTheme.CHECKMATE to PuzzleCount(total = 3, remaining = 3),
            )

            val counts = service.countByTheme(visitor)

            counts.keys.toList() shouldBe PuzzleTheme.entries
            counts[PuzzleTheme.CHECKMATE] shouldBe PuzzleCount(total = 3, remaining = 3)
            counts[PuzzleTheme.SKEWER] shouldBe PuzzleCount(total = 2, remaining = 1)
            counts[PuzzleTheme.FORK] shouldBe PuzzleCount(total = 0, remaining = 0)
        }
    }
})
