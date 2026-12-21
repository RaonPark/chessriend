package org.raonpark.chessriend.game.application

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.GameAnalysisData
import org.raonpark.chessriend.game.domain.MoveEvaluationData
import org.raonpark.chessriend.game.domain.OpeningFilter
import org.raonpark.chessriend.game.domain.OpeningLine
import org.raonpark.chessriend.game.domain.OutcomeCounts
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.OpeningBook

class OpeningSummaryServiceTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>()
    val analysisRepository = mockk<GameAnalysisRepository>()
    val openingBook = mockk<OpeningBook>()
    val service = OpeningSummaryService(gameRepository, analysisRepository, openingBook)

    val italian = OpeningFilter.Family("Italian Game")
    val italianLine = OpeningLine(listOf("e4", "e5", "Nf3", "Nc6", "Bc4"), "r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3")

    /** 백이 [whiteLoss], 흑이 [blackLoss] 만큼 cp를 잃은 두 수짜리 분석 (acpl = 그 값) */
    fun analysis(whiteLoss: Int, blackLoss: Int) = GameAnalysisData(
        evaluations = listOf(
            MoveEvaluationData(0, EvalScore(cp = 0), EvalScore(cp = -whiteLoss), cpLoss = whiteLoss, classification = null),
            MoveEvaluationData(1, EvalScore(cp = -whiteLoss), EvalScore(cp = -whiteLoss + blackLoss), cpLoss = blackLoss, classification = null),
        ),
        depth = 18,
        analyzedAt = "2026-12-18T09:00:00Z",
    )

    beforeEach { clearMocks(gameRepository, analysisRepository, openingBook) }

    describe("getOpeningSummary") {
        it("전적과 대표 라인, 게임마다 내 쪽 cp loss의 평균") {
            coEvery { gameRepository.countOutcomes(italian) } returns OutcomeCounts(wins = 3, draws = 1, losses = 2)
            coEvery { gameRepository.findAnalyzedOwnerColors(italian) } returns mapOf(1L to Color.WHITE, 2L to Color.BLACK)
            coEvery { analysisRepository.findByGameIds(listOf(1L, 2L)) } returns mapOf(
                1L to analysis(whiteLoss = 40, blackLoss = 90), // 내가 백 → 40
                2L to analysis(whiteLoss = 10, blackLoss = 25), // 내가 흑 → 25
            )
            every { openingBook.lineOf("Italian Game") } returns italianLine

            val summary = service.getOpeningSummary(italian)

            summary.record shouldBe OutcomeCounts(3, 1, 2)
            summary.line shouldBe italianLine
            summary.analyzedCount shouldBe 2
            summary.avgAcpl shouldBe 33 // (40 + 25) / 2 = 32.5 → 반올림
        }

        it("변화를 고르면 \"패밀리: 변화\" 이름으로 대표 라인을 찾는다") {
            val twoKnights = OpeningFilter.Variation("Italian Game", "Two Knights Defense")
            coEvery { gameRepository.countOutcomes(twoKnights) } returns OutcomeCounts(1, 0, 0)
            coEvery { gameRepository.findAnalyzedOwnerColors(twoKnights) } returns emptyMap()
            every { openingBook.lineOf("Italian Game: Two Knights Defense") } returns null

            service.getOpeningSummary(twoKnights).line shouldBe null
        }

        it("분석한 게임이 없으면 분석을 읽지 않고 평균은 null") {
            coEvery { gameRepository.countOutcomes(italian) } returns OutcomeCounts(0, 0, 4)
            coEvery { gameRepository.findAnalyzedOwnerColors(italian) } returns emptyMap()
            every { openingBook.lineOf("Italian Game") } returns italianLine

            val summary = service.getOpeningSummary(italian)

            summary.analyzedCount shouldBe 0
            summary.avgAcpl shouldBe null
            coVerify(exactly = 0) { analysisRepository.findByGameIds(any()) }
        }

        it("수가 없어 cp loss를 낼 수 없는 분석은 평균에서 뺀다") {
            coEvery { gameRepository.countOutcomes(italian) } returns OutcomeCounts(1, 0, 1)
            coEvery { gameRepository.findAnalyzedOwnerColors(italian) } returns mapOf(1L to Color.WHITE, 2L to Color.WHITE)
            coEvery { analysisRepository.findByGameIds(listOf(1L, 2L)) } returns mapOf(
                1L to analysis(whiteLoss = 50, blackLoss = 0),
                2L to GameAnalysisData(evaluations = emptyList(), depth = 18, analyzedAt = "2026-12-18T09:00:00Z"),
            )
            every { openingBook.lineOf("Italian Game") } returns italianLine

            val summary = service.getOpeningSummary(italian)

            summary.analyzedCount shouldBe 1
            summary.avgAcpl shouldBe 50
        }
    }
})
