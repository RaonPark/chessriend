package org.raonpark.chessriend.game.adapter.out.engine

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis
import org.raonpark.chessriend.game.domain.analysis.EngineLine

private const val WHITE_TO_MOVE = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
private const val BLACK_TO_MOVE = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"

class UciParserCandidatesTest : DescribeSpec({

    describe("extractCandidates") {
        it("가장 깊고 모든 순위가 갖춰진 깊이의 후보를 순위대로, 수순까지 담는다") {
            val lines = listOf(
                "info depth 20 multipv 1 score cp 30 pv e2e4 e7e5",
                "info depth 20 multipv 2 score cp 25 pv d2d4 d7d5",
                "info depth 21 multipv 1 score cp 35 nodes 1 pv e2e4 e7e5 g1f3",
                "info depth 21 multipv 2 score cp 20 pv d2d4 g8f6",
                "bestmove e2e4 ponder e7e5",
            )

            UciParser.extractCandidates(lines, WHITE_TO_MOVE) shouldBe CandidateAnalysis(
                lines = listOf(
                    EngineLine("e2e4", EvalScore(cp = 35), listOf("e2e4", "e7e5", "g1f3")),
                    EngineLine("d2d4", EvalScore(cp = 20), listOf("d2d4", "g8f6")),
                ),
                depth = 21,
            )
        }

        it("시간이 다 돼서 마지막 깊이가 덜 끝났으면 그 앞 깊이를 쓴다") {
            val lines = listOf(
                "info depth 24 multipv 1 score cp 30 pv e2e4",
                "info depth 24 multipv 2 score cp 25 pv d2d4",
                "info depth 25 multipv 1 score cp 40 pv c2c4",
                "bestmove c2c4",
            )

            val result = UciParser.extractCandidates(lines, WHITE_TO_MOVE)!!
            result.depth shouldBe 24
            result.lines.map { it.move } shouldBe listOf("e2e4", "d2d4")
        }

        it("흑 차례면 점수를 백 관점으로 뒤집는다") {
            val lines = listOf(
                "info depth 18 multipv 1 score mate 3 pv d8h4",
                "info depth 18 multipv 2 score cp 40 pv e7e5",
                "bestmove d8h4",
            )

            UciParser.extractCandidates(lines, BLACK_TO_MOVE)!!.lines.map { it.score } shouldBe
                listOf(EvalScore(mate = -3), EvalScore(cp = -40))
        }

        it("lowerbound·upperbound 라인은 읽지 않는다") {
            val lines = listOf(
                "info depth 22 multipv 1 score cp 30 pv e2e4",
                "info depth 23 multipv 1 score cp 80 lowerbound pv g1f3",
                "bestmove e2e4",
            )

            UciParser.extractCandidates(lines, WHITE_TO_MOVE)!!.lines.single().move shouldBe "e2e4"
        }

        it("bestmove 뒤의 라인은 읽지 않는다") {
            val lines = listOf(
                "info depth 10 multipv 1 score cp 30 pv e2e4",
                "bestmove e2e4",
                "info depth 30 multipv 1 score cp 99 pv a2a3",
            )

            UciParser.extractCandidates(lines, WHITE_TO_MOVE)!!.depth shouldBe 10
        }

        it("수순이 있는 점수 라인이 하나도 없으면 null") {
            UciParser.extractCandidates(listOf("info depth 1 multipv 1 score cp 20", "bestmove (none)"), WHITE_TO_MOVE).shouldBeNull()
        }
    }
})
