package org.raonpark.chessriend.game.domain.puzzle

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.GamePhase
import java.time.Instant

class PuzzleTest : DescribeSpec({

    fun puzzle(solution: List<String>, opponentClassification: String = "blunder") = Puzzle(
        id = null,
        gameId = 1L,
        moveIndex = 10,
        color = Color.WHITE,
        fen = "fen",
        lastMove = "e7e5",
        lastMoveSan = "e5",
        opponentClassification = opponentClassification,
        solution = solution,
        playedSan = "Nf3",
        foundInGame = false,
        createdAt = Instant.parse("2026-12-07T00:00:00Z"),
    )

    describe("불변식") {
        it("정답은 내 수로 끝나야 한다(홀수 길이)") {
            shouldThrow<IllegalArgumentException> { puzzle(listOf("e2e4", "e7e5")) }
        }

        it("정답이 비어 있으면 안 된다") {
            shouldThrow<IllegalArgumentException> { puzzle(emptyList()) }
        }

        it("상대 수 분류는 mistake·blunder 만(전술 기회)") {
            shouldThrow<IllegalArgumentException> { puzzle(listOf("e2e4"), opponentClassification = "inaccuracy") }
        }
    }

    describe("playerMoveCount") {
        it("내가 둬야 하는 수의 개수") {
            puzzle(listOf("e2e4")).playerMoveCount shouldBe 1
            puzzle(listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5")).playerMoveCount shouldBe 3
        }
    }

    describe("내 실수 퍼즐") {
        val best = MistakeCandidate("e6f5", EvalScore(cp = -363), CandidateGrade.BEST)
        val good = MistakeCandidate("f7f6", EvalScore(cp = -130), CandidateGrade.GOOD)
        val bad = MistakeCandidate("b4d6", EvalScore(mate = 7), CandidateGrade.BAD)

        fun mistake(
            solution: List<String> = listOf("e6f5"),
            playedClassification: String? = "mistake",
            phase: GamePhase? = GamePhase.ENDGAME,
            candidates: List<MistakeCandidate> = listOf(best, good, bad),
            bestLine: List<String> = listOf("e6f5", "f1e2"),
            foundInGame: Boolean = false,
            themes: Set<PuzzleTheme> = emptySet(),
        ) = Puzzle(
            id = null,
            gameId = 1L,
            mode = PuzzleMode.MISTAKE,
            moveIndex = 55,
            color = Color.BLACK,
            fen = "fen",
            lastMove = "f4e5",
            lastMoveSan = "Be5",
            opponentClassification = null,
            solution = solution,
            playedSan = "Bd6",
            foundInGame = foundInGame,
            themes = themes,
            playedClassification = playedClassification,
            phase = phase,
            candidates = candidates,
            bestLine = bestLine,
            createdAt = Instant.parse("2026-12-24T00:00:00Z"),
        )

        it("괜찮은 수와 정답을 후보에서 꺼낸다") {
            val puzzle = mistake()
            puzzle.goodMoves shouldBe listOf("f7f6")
            puzzle.answer shouldBe best
        }

        it("정답은 엔진 최선수 한 수다") {
            shouldThrow<IllegalArgumentException> { mistake(solution = listOf("e6f5", "f1e2", "f5e4")) }
            shouldThrow<IllegalArgumentException> { mistake(solution = listOf("f7f6")) }
            shouldThrow<IllegalArgumentException> { mistake(candidates = listOf(good, bad)) }
            shouldThrow<IllegalArgumentException> { mistake(candidates = listOf(best, best.copy(move = "f7f6"))) }
        }

        it("내 수 분류는 mistake·blunder 만") {
            shouldThrow<IllegalArgumentException> { mistake(playedClassification = "inaccuracy") }
            shouldThrow<IllegalArgumentException> { mistake(playedClassification = null) }
        }

        it("장면 단계가 있어야 한다") {
            shouldThrow<IllegalArgumentException> { mistake(phase = null) }
        }

        it("정답 수순은 정답으로 시작한다") {
            shouldThrow<IllegalArgumentException> { mistake(bestLine = listOf("f7f6")) }
            shouldThrow<IllegalArgumentException> { mistake(bestLine = emptyList()) }
        }

        it("실전에서 찾은 퍼즐이나 테마는 없다") {
            shouldThrow<IllegalArgumentException> { mistake(foundInGame = true) }
            shouldThrow<IllegalArgumentException> { mistake(themes = setOf(PuzzleTheme.FORK)) }
        }

        it("전술 퍼즐에는 후보가 없어 괜찮은 수·정답 평가가 없다") {
            puzzle(listOf("e2e4")).goodMoves shouldBe emptyList()
            puzzle(listOf("e2e4")).answer shouldBe null
        }
    }
})
