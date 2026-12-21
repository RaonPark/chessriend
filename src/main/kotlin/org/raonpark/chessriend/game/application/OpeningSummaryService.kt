package org.raonpark.chessriend.game.application

import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.OpeningFilter
import org.raonpark.chessriend.game.domain.OpeningSummary
import org.raonpark.chessriend.game.domain.analysis.GameAnalysisSummary
import org.raonpark.chessriend.game.port.`in`.GetOpeningSummaryUseCase
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.game.port.out.OpeningBook
import org.springframework.stereotype.Service

/**
 * 오프닝 머리판.
 * cp loss는 DB에 따로 저장하지 않아(목록 요약과 같이 읽을 때 계산) 그 오프닝의 분석을 모두 읽는다.
 * 한 오프닝에 분석한 게임이 수백 판이면 느려질 수 있다 — 그때는 게임별 요약을 저장하는 쪽으로 바꾼다.
 */
@Service
class OpeningSummaryService(
    private val gameRepository: GameRepository,
    private val gameAnalysisRepository: GameAnalysisRepository,
    private val openingBook: OpeningBook,
) : GetOpeningSummaryUseCase {

    override suspend fun getOpeningSummary(filter: OpeningFilter): OpeningSummary {
        val record = gameRepository.countOutcomes(filter)
        val ownerColors = gameRepository.findAnalyzedOwnerColors(filter)
        val ownerAcpls = if (ownerColors.isEmpty()) {
            emptyList()
        } else {
            gameAnalysisRepository.findByGameIds(ownerColors.keys.toList()).mapNotNull { (gameId, analysis) ->
                val summary = GameAnalysisSummary.from(analysis)
                when (ownerColors[gameId]) {
                    Color.WHITE -> summary.white.acpl
                    Color.BLACK -> summary.black.acpl
                    null -> null
                }
            }
        }
        return OpeningSummary.of(filter, openingBook.lineOf(filter.lineName), record, ownerAcpls)
    }
}
