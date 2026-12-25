package org.raonpark.chessriend.game.adapter.out.persistence

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.GameResult
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.Move
import org.raonpark.chessriend.game.domain.MoveEvaluationData
import org.raonpark.chessriend.game.domain.Player
import org.raonpark.chessriend.game.domain.Players
import org.raonpark.chessriend.game.domain.TimeCategory
import org.raonpark.chessriend.game.domain.TimeControl
import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.analysis.GamePhase
import org.raonpark.chessriend.game.domain.puzzle.CandidateGrade
import org.raonpark.chessriend.game.domain.puzzle.MistakeCandidate
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleCounts
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleAttempt
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.domain.puzzle.PuzzleScope
import org.raonpark.chessriend.game.domain.puzzle.PuzzleOutcome
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SpringBootTest
@ActiveProfiles("test")
class PuzzlePersistenceAdapterTest {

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

    @Autowired
    lateinit var gameAdapter: GamePersistenceAdapter

    @Autowired
    lateinit var analysisAdapter: GameAnalysisPersistenceAdapter

    @Autowired
    lateinit var puzzleAdapter: PuzzlePersistenceAdapter

    // 게임을 모두 지우면 분석·퍼즐·생성 표시가 CASCADE 로 함께 지워진다 → 테스트마다 빈 상태
    @BeforeEach
    fun clean() = runTest { gameAdapter.deleteAll() }

    private suspend fun savedGameId(sourceGameId: String): Long {
        val game = gameAdapter.save(
            Game(
                id = null,
                source = GameSource.LICHESS,
                sourceGameId = sourceGameId,
                ownerUsername = "me",
                players = Players(white = Player("me", 1500), black = Player("opp", 1500)),
                moves = listOf(Move(1, Color.WHITE, "e4", "fen", 5.seconds, null)),
                result = GameResult.WHITE_WIN,
                timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
                opening = null,
                pgn = "1. e4 1-0",
                playedAt = Instant.parse("2026-04-10T12:00:00Z"),
                importedAt = Instant.now(),
            ),
        )
        return requireNotNull(game.id)
    }

    private fun puzzle(
        gameId: Long,
        moveIndex: Int,
        solution: List<String> = listOf("d1h5", "g7g6", "h5e5"),
        themes: Set<PuzzleTheme> = setOf(PuzzleTheme.FORK, PuzzleTheme.HANGING_PIECE),
    ) = Puzzle(
        id = null,
        gameId = gameId,
        moveIndex = moveIndex,
        color = Color.BLACK,
        fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
        lastMove = "f7f6",
        lastMoveSan = "f6",
        opponentClassification = "blunder",
        solution = solution,
        playedSan = "Nf3",
        foundInGame = true,
        themes = themes,
        createdAt = Instant.parse("2026-12-07T00:00:00Z"),
    )

    private fun mistake(
        gameId: Long,
        moveIndex: Int,
        classification: String = "mistake",
        phase: GamePhase = GamePhase.ENDGAME,
    ) = Puzzle(
        id = null,
        gameId = gameId,
        mode = PuzzleMode.MISTAKE,
        moveIndex = moveIndex,
        color = Color.BLACK,
        fen = "8/1p3p2/p3k3/3pB3/1b1P2p1/6P1/PP3P2/5K2 b - - 2 28",
        lastMove = "f4e5",
        lastMoveSan = "Be5",
        opponentClassification = null,
        solution = listOf("e6f5"),
        playedSan = "Bd6",
        foundInGame = false,
        playedClassification = classification,
        phase = phase,
        candidates = listOf(
            MistakeCandidate("e6f5", EvalScore(cp = -363), CandidateGrade.BEST),
            MistakeCandidate("f7f6", EvalScore(cp = -130), CandidateGrade.GOOD),
            MistakeCandidate("b4d6", EvalScore(mate = 7), CandidateGrade.BAD),
        ),
        bestLine = listOf("e6f5", "f1e2", "f5e4"),
        createdAt = Instant.parse("2026-12-24T00:00:00Z"),
    )

    private val TACTICS = PuzzleScope(mode = PuzzleMode.TACTIC)
    private val MISTAKES = PuzzleScope(mode = PuzzleMode.MISTAKE)

    private val visitor = VisitorId.parse("3f2a8a3c-6a8e-4c43-9a0d-6f1d2a4b5c6d")
    private val otherVisitor = VisitorId.parse("00000000-0000-4000-8000-000000000001")

    private fun attempt(puzzleId: Long, outcome: PuzzleOutcome = PuzzleOutcome.SOLVED) = PuzzleAttempt(
        visitorId = visitor,
        puzzleId = puzzleId,
        outcome = outcome,
        hintUsed = false,
        attemptedAt = Instant.parse("2026-12-07T12:00:00Z"),
    )

    private suspend fun saveAnalysis(gameId: Long, analyzedAt: String = "2026-12-07T00:00:00Z") {
        analysisAdapter.save(
            gameId,
            GameAnalysisData(
                evaluations = listOf(MoveEvaluationData(0, EvalScore(20, null), EvalScore(15, null), 5, null)),
                depth = 18,
                analyzedAt = analyzedAt,
            ),
        )
    }

    @Nested
    inner class ReplaceForGame {
        @Test
        fun `퍼즐을 저장하고 모든 필드가 그대로 조회된다`() = runTest {
            val gameId = savedGameId("puzzle-save-1")
            val expected = puzzle(gameId, moveIndex = 5)

            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(expected))

            val found = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))
            assertEquals(expected, found.copy(id = null))
            assertTrue(found.id != null)
        }

        @Test
        fun `다시 생성하면 새 목록에 없는 자리의 퍼즐은 지우고 새 자리는 추가한다`() = runTest {
            val gameId = savedGameId("puzzle-replace-1")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3), puzzle(gameId, 7)))
            assertEquals(2, puzzleAdapter.count(TACTICS, null).total)

            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 9, solution = listOf("e2e4"))))

            assertEquals(1, puzzleAdapter.count(TACTICS, null).total)
            val found = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))
            assertEquals(9, found.moveIndex)
            assertEquals(listOf("e2e4"), found.solution)
        }

        @Test
        fun `같은 자리의 퍼즐은 ID 를 유지한 채 내용만 갱신한다 — 풀이 기록이 끊기지 않게`() = runTest {
            val gameId = savedGameId("puzzle-upsert-1")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))
            val before = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))
            puzzleAdapter.recordFirst(attempt(requireNotNull(before.id)))

            puzzleAdapter.replaceForGame(
                gameId,
                PuzzleMode.TACTIC,
                listOf(puzzle(gameId, 3, solution = listOf("e2e4"), themes = setOf(PuzzleTheme.SKEWER))),
            )

            val after = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))
            assertEquals(before.id, after.id)
            assertEquals(listOf("e2e4"), after.solution)
            assertEquals(setOf(PuzzleTheme.SKEWER), after.themes)
            assertEquals(PuzzleCount(total = 1, remaining = 0), puzzleAdapter.count(TACTICS, visitor))
        }

        @Test
        fun `다른 게임의 퍼즐은 건드리지 않는다`() = runTest {
            val a = savedGameId("puzzle-other-a")
            val b = savedGameId("puzzle-other-b")
            puzzleAdapter.replaceForGame(a, PuzzleMode.TACTIC, listOf(puzzle(a, 3)))
            puzzleAdapter.replaceForGame(b, PuzzleMode.TACTIC, listOf(puzzle(b, 3)))

            puzzleAdapter.replaceForGame(a, PuzzleMode.TACTIC, emptyList())

            assertEquals(1, puzzleAdapter.count(TACTICS, null).total)
            assertEquals(b, requireNotNull(puzzleAdapter.findRandom(PuzzleFilter())).gameId)
        }
    }

    @Nested
    inner class FindRandom {
        @Test
        fun `퍼즐이 없으면 null`() = runTest {
            assertNull(puzzleAdapter.findRandom(PuzzleFilter()))
        }

        @Test
        fun `excludeId 는 고르지 않는다`() = runTest {
            val gameId = savedGameId("puzzle-random-1")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3), puzzle(gameId, 7)))
            val first = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))

            repeat(5) {
                assertNotEquals(first.id, requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(excludeId = first.id))).id)
            }
        }

        @Test
        fun `제외하고 나면 남는 게 없으면 null`() = runTest {
            val gameId = savedGameId("puzzle-random-2")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))
            val only = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))

            assertNull(puzzleAdapter.findRandom(PuzzleFilter(excludeId = only.id)))
        }
    }

    @Nested
    inner class Themes {
        @Test
        fun `테마가 없는 퍼즐도 빈 집합으로 저장·조회된다`() = runTest {
            val gameId = savedGameId("puzzle-theme-empty")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3, themes = emptySet())))

            assertEquals(emptySet<PuzzleTheme>(), requireNotNull(puzzleAdapter.findRandom(PuzzleFilter())).themes)
        }

        @Test
        fun `테마를 고르면 그 테마가 붙은 퍼즐만 고르고 센다`() = runTest {
            val gameId = savedGameId("puzzle-theme-filter")
            puzzleAdapter.replaceForGame(
                gameId,
                PuzzleMode.TACTIC,
                listOf(
                    puzzle(gameId, 3, themes = setOf(PuzzleTheme.FORK)),
                    puzzle(gameId, 5, themes = setOf(PuzzleTheme.FORK, PuzzleTheme.CHECKMATE)),
                    puzzle(gameId, 7, themes = setOf(PuzzleTheme.SKEWER)),
                ),
            )

            assertEquals(2, puzzleAdapter.count(PuzzleScope(theme = PuzzleTheme.FORK), null).total)
            assertEquals(0, puzzleAdapter.count(PuzzleScope(theme = PuzzleTheme.ZUGZWANG), null).total)
            repeat(5) {
                assertTrue(PuzzleTheme.FORK in requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(scope = PuzzleScope(theme = PuzzleTheme.FORK)))).themes)
            }
            assertEquals(7, requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(scope = PuzzleScope(theme = PuzzleTheme.SKEWER)))).moveIndex)
            assertNull(puzzleAdapter.findRandom(PuzzleFilter(scope = PuzzleScope(theme = PuzzleTheme.ZUGZWANG))))
        }

        @Test
        fun `테마와 제외를 함께 적용한다`() = runTest {
            val gameId = savedGameId("puzzle-theme-exclude")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3, themes = setOf(PuzzleTheme.SKEWER))))
            val only = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(scope = PuzzleScope(theme = PuzzleTheme.SKEWER))))

            assertNull(puzzleAdapter.findRandom(PuzzleFilter(scope = PuzzleScope(theme = PuzzleTheme.SKEWER), excludeId = only.id)))
        }

        @Test
        fun `테마별 퍼즐 수 — 한 퍼즐이 여러 테마에 세어지고, 없는 테마는 빠진다`() = runTest {
            val gameId = savedGameId("puzzle-theme-count")
            puzzleAdapter.replaceForGame(
                gameId,
                PuzzleMode.TACTIC,
                listOf(
                    puzzle(gameId, 3, themes = setOf(PuzzleTheme.FORK)),
                    puzzle(gameId, 5, themes = setOf(PuzzleTheme.FORK, PuzzleTheme.CHECKMATE)),
                    puzzle(gameId, 7, themes = emptySet()),
                ),
            )

            assertEquals(
                mapOf(PuzzleTheme.FORK to PuzzleCount(2, 2), PuzzleTheme.CHECKMATE to PuzzleCount(1, 1)),
                puzzleAdapter.countByTheme(null),
            )
        }
    }

    @Nested
    inner class Attempts {
        @Test
        fun `방문자가 푼 퍼즐은 그 방문자에게만 빠지고 남은 수가 줄어든다`() = runTest {
            val gameId = savedGameId("puzzle-attempt-1")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3), puzzle(gameId, 7)))
            val solved = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))

            assertTrue(puzzleAdapter.recordFirst(attempt(requireNotNull(solved.id))))

            repeat(5) {
                val next = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(unsolvedBy = visitor)))
                assertNotEquals(solved.id, next.id)
            }
            assertEquals(PuzzleCount(total = 2, remaining = 1), puzzleAdapter.count(TACTICS, visitor))
            // 다른 방문자·방문자 모름은 영향 없음
            assertEquals(PuzzleCount(total = 2, remaining = 2), puzzleAdapter.count(TACTICS, otherVisitor))
            assertEquals(PuzzleCount(total = 2, remaining = 2), puzzleAdapter.count(TACTICS, null))
        }

        @Test
        fun `다 풀면 안 푼 퍼즐 조건으로는 null 이고, 조건 없이는 푼 퍼즐도 나온다`() = runTest {
            val gameId = savedGameId("puzzle-attempt-all")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))
            val only = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))
            puzzleAdapter.recordFirst(attempt(requireNotNull(only.id), PuzzleOutcome.FAILED))

            assertNull(puzzleAdapter.findRandom(PuzzleFilter(unsolvedBy = visitor)))
            assertEquals(only.id, requireNotNull(puzzleAdapter.findRandom(PuzzleFilter())).id)
        }

        @Test
        fun `테마별 수에 남은 수가 함께 나온다`() = runTest {
            val gameId = savedGameId("puzzle-attempt-theme")
            puzzleAdapter.replaceForGame(
                gameId,
                PuzzleMode.TACTIC,
                listOf(
                    puzzle(gameId, 3, themes = setOf(PuzzleTheme.FORK)),
                    puzzle(gameId, 5, themes = setOf(PuzzleTheme.FORK, PuzzleTheme.CHECKMATE)),
                ),
            )
            val mate = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(scope = PuzzleScope(theme = PuzzleTheme.CHECKMATE))))
            puzzleAdapter.recordFirst(attempt(requireNotNull(mate.id)))

            assertEquals(
                mapOf(PuzzleTheme.FORK to PuzzleCount(2, 1), PuzzleTheme.CHECKMATE to PuzzleCount(1, 0)),
                puzzleAdapter.countByTheme(visitor),
            )
            assertEquals(PuzzleCount(total = 1, remaining = 0), puzzleAdapter.count(PuzzleScope(theme = PuzzleTheme.CHECKMATE), visitor))
        }

        @Test
        fun `같은 퍼즐을 다시 기록하면 첫 기록을 유지한다`() = runTest {
            val gameId = savedGameId("puzzle-attempt-dup")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))
            val id = requireNotNull(requireNotNull(puzzleAdapter.findRandom(PuzzleFilter())).id)

            assertTrue(puzzleAdapter.recordFirst(attempt(id, PuzzleOutcome.FAILED)))
            assertFalse(puzzleAdapter.recordFirst(attempt(id, PuzzleOutcome.SOLVED)))
        }

        @Test
        fun `없는 퍼즐은 기록하지 않는다`() = runTest {
            assertFalse(puzzleAdapter.recordFirst(attempt(puzzleId = 404L)))
        }

        @Test
        fun `퍼즐이 지워지면 풀이 기록도 지워진다`() = runTest {
            val gameId = savedGameId("puzzle-attempt-cascade")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))
            val id = requireNotNull(requireNotNull(puzzleAdapter.findRandom(PuzzleFilter())).id)
            puzzleAdapter.recordFirst(attempt(id))

            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, emptyList())
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))

            // 새로 만든 퍼즐(새 ID)이라 기록이 없다
            assertEquals(PuzzleCount(total = 1, remaining = 1), puzzleAdapter.count(TACTICS, visitor))
        }
    }

    @Nested
    inner class Mistakes {
        @Test
        fun `내 실수 퍼즐을 저장하고 후보·수순·단계까지 그대로 조회된다`() = runTest {
            val gameId = savedGameId("mistake-save")
            val expected = mistake(gameId, moveIndex = 55)

            puzzleAdapter.replaceForGame(gameId, PuzzleMode.MISTAKE, listOf(expected))

            val found = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(scope = MISTAKES)))
            assertEquals(expected, found.copy(id = null))
        }

        @Test
        fun `같은 자리에 전술 퍼즐과 내 실수 퍼즐이 함께 있을 수 있고, 종류마다 따로 고른다`() = runTest {
            val gameId = savedGameId("mistake-coexist")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 55)))
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.MISTAKE, listOf(mistake(gameId, 55)))

            assertEquals(PuzzleMode.TACTIC, requireNotNull(puzzleAdapter.findRandom(PuzzleFilter())).mode)
            assertEquals(PuzzleMode.MISTAKE, requireNotNull(puzzleAdapter.findRandom(PuzzleFilter(scope = MISTAKES))).mode)
            assertEquals(1, puzzleAdapter.count(TACTICS, null).total)
            assertEquals(1, puzzleAdapter.count(MISTAKES, null).total)
        }

        @Test
        fun `한 종류를 다시 만들어도 다른 종류의 퍼즐과 풀이 기록은 그대로다`() = runTest {
            val gameId = savedGameId("mistake-replace-mode")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.MISTAKE, listOf(mistake(gameId, 3)))
            val tactic = requireNotNull(puzzleAdapter.findRandom(PuzzleFilter()))
            puzzleAdapter.recordFirst(attempt(requireNotNull(tactic.id)))

            puzzleAdapter.replaceForGame(gameId, PuzzleMode.MISTAKE, emptyList())

            assertEquals(PuzzleCount(total = 1, remaining = 0), puzzleAdapter.count(TACTICS, visitor))
            assertEquals(0, puzzleAdapter.count(MISTAKES, null).total)
        }

        @Test
        fun `분류·단계로 좁혀 고르고 센다`() = runTest {
            val gameId = savedGameId("mistake-filter")
            puzzleAdapter.replaceForGame(
                gameId,
                PuzzleMode.MISTAKE,
                listOf(
                    mistake(gameId, 11, classification = "blunder", phase = GamePhase.OPENING),
                    mistake(gameId, 31, classification = "mistake", phase = GamePhase.MIDDLEGAME),
                    mistake(gameId, 55, classification = "blunder", phase = GamePhase.ENDGAME),
                ),
            )

            assertEquals(2, puzzleAdapter.count(PuzzleScope(mode = PuzzleMode.MISTAKE, classification = "blunder"), null).total)
            assertEquals(1, puzzleAdapter.count(PuzzleScope(mode = PuzzleMode.MISTAKE, phase = GamePhase.MIDDLEGAME), null).total)
            val middle = PuzzleFilter(scope = PuzzleScope(mode = PuzzleMode.MISTAKE, phase = GamePhase.MIDDLEGAME))
            assertEquals(31, requireNotNull(puzzleAdapter.findRandom(middle)).moveIndex)
        }

        @Test
        fun `분류별·단계별 수에 남은 수가 함께 나오고, 전술 퍼즐은 세지 않는다`() = runTest {
            val gameId = savedGameId("mistake-counts")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3)))
            puzzleAdapter.replaceForGame(
                gameId,
                PuzzleMode.MISTAKE,
                listOf(
                    mistake(gameId, 11, classification = "blunder", phase = GamePhase.OPENING),
                    mistake(gameId, 55, classification = "mistake", phase = GamePhase.ENDGAME),
                ),
            )
            val opening = PuzzleFilter(scope = PuzzleScope(mode = PuzzleMode.MISTAKE, phase = GamePhase.OPENING))
            puzzleAdapter.recordFirst(attempt(requireNotNull(requireNotNull(puzzleAdapter.findRandom(opening)).id)))

            assertEquals(
                MistakePuzzleCounts(
                    total = PuzzleCount(2, 1),
                    byClassification = mapOf("blunder" to PuzzleCount(1, 0), "mistake" to PuzzleCount(1, 1)),
                    byPhase = mapOf(GamePhase.OPENING to PuzzleCount(1, 0), GamePhase.ENDGAME to PuzzleCount(1, 1)),
                ),
                puzzleAdapter.countMistakes(visitor),
            )
        }

        @Test
        fun `테마별 수는 전술 퍼즐만 센다`() = runTest {
            val gameId = savedGameId("mistake-themes")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, listOf(puzzle(gameId, 3, themes = setOf(PuzzleTheme.FORK))))
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.MISTAKE, listOf(mistake(gameId, 3)))

            assertEquals(mapOf(PuzzleTheme.FORK to PuzzleCount(1, 1)), puzzleAdapter.countByTheme(null))
        }
    }

    @Nested
    inner class PendingGeneration {
        @Test
        fun `분석은 있는데 생성 표시가 없는 게임만 백필 대상이다`() = runTest {
            val analyzed = savedGameId("puzzle-pending-analyzed")
            val notAnalyzed = savedGameId("puzzle-pending-none")
            saveAnalysis(analyzed)

            assertEquals(listOf(analyzed), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 10))
            assertTrue(notAnalyzed !in puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 10))
        }

        @Test
        fun `생성 표시는 종류마다 따로다 — 전술만 만든 게임은 내 실수 백필 대상이다`() = runTest {
            val gameId = savedGameId("puzzle-pending-mode")
            saveAnalysis(gameId)

            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, emptyList())

            assertEquals(emptyList<Long>(), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 10))
            assertEquals(listOf(gameId), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.MISTAKE, limit = 10))
        }

        @Test
        fun `퍼즐이 0개여도 생성 표시가 남아 다시 대상이 되지 않는다`() = runTest {
            val gameId = savedGameId("puzzle-pending-done")
            saveAnalysis(gameId)

            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, emptyList())

            assertEquals(emptyList<Long>(), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 10))
        }
    }

    @Nested
    inner class PendingGenerationBatch {
        @Test
        fun `최근에 분석한 게임부터 정한 수만큼만 가져오고, 제외한 게임은 뺀다`() = runTest {
            val old = savedGameId("puzzle-batch-old")
            val middle = savedGameId("puzzle-batch-middle")
            val recent = savedGameId("puzzle-batch-recent")
            saveAnalysis(old, analyzedAt = "2026-12-01T00:00:00Z")
            saveAnalysis(middle, analyzedAt = "2026-12-02T00:00:00Z")
            saveAnalysis(recent, analyzedAt = "2026-12-03T00:00:00Z")

            assertEquals(listOf(recent, middle), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 2))
            assertEquals(
                listOf(middle, old),
                puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 2, excluding = setOf(recent)),
            )
        }

        @Test
        fun `생성 표시가 분석보다 오래됐으면 다시 대상이 된다`() = runTest {
            val gameId = savedGameId("puzzle-batch-stale")
            saveAnalysis(gameId, analyzedAt = "2026-12-01T00:00:00Z")
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, emptyList())
            assertEquals(emptyList<Long>(), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 10))

            saveAnalysis(gameId, analyzedAt = Instant.now().plusSeconds(60).toString())

            assertEquals(listOf(gameId), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 10))
        }
    }

    @Nested
    inner class CascadeOnGameDelete {
        @Test
        fun `게임을 지우면 그 게임의 퍼즐도 지워진다`() = runTest {
            val deleted = savedGameId("puzzle-cascade-1")
            val kept = savedGameId("puzzle-cascade-2")
            puzzleAdapter.replaceForGame(deleted, PuzzleMode.TACTIC, listOf(puzzle(deleted, 3), puzzle(deleted, 7)))
            puzzleAdapter.replaceForGame(kept, PuzzleMode.TACTIC, listOf(puzzle(kept, 3)))

            gameAdapter.deleteById(deleted)

            assertEquals(1, puzzleAdapter.count(TACTICS, null).total)
            assertEquals(kept, requireNotNull(puzzleAdapter.findRandom(PuzzleFilter())).gameId)
        }

        @Test
        fun `여러 게임을 한 번에 지워도 퍼즐이 함께 지워진다`() = runTest {
            val a = savedGameId("puzzle-cascade-batch-a")
            val b = savedGameId("puzzle-cascade-batch-b")
            puzzleAdapter.replaceForGame(a, PuzzleMode.TACTIC, listOf(puzzle(a, 3)))
            puzzleAdapter.replaceForGame(b, PuzzleMode.TACTIC, listOf(puzzle(b, 3)))

            gameAdapter.deleteByIds(listOf(a, b))

            assertEquals(0, puzzleAdapter.count(TACTICS, null).total)
        }

        @Test
        fun `게임을 지우면 생성 표시도 지워진다 — 같은 게임을 다시 가져와 분석하면 새로 만든다`() = runTest {
            val gameId = savedGameId("puzzle-cascade-marker")
            saveAnalysis(gameId)
            puzzleAdapter.replaceForGame(gameId, PuzzleMode.TACTIC, emptyList())

            gameAdapter.deleteById(gameId)
            val reimported = savedGameId("puzzle-cascade-marker")
            saveAnalysis(reimported)

            assertEquals(listOf(reimported), puzzleAdapter.findGameIdsPendingGeneration(PuzzleMode.TACTIC, limit = 10))
        }
    }
}
