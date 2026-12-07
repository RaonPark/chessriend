package org.raonpark.chessriend.game.domain.puzzle

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.Color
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
})
