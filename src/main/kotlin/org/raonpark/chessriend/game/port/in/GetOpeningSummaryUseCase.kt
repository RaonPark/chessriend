package org.raonpark.chessriend.game.port.`in`

import org.raonpark.chessriend.game.domain.OpeningFilter
import org.raonpark.chessriend.game.domain.OpeningSummary

/** 메인 화면에서 오프닝을 골랐을 때 위에 나오는 머리판 — 대표 장면·수순, 전적, 내 쪽 cp loss 평균 */
interface GetOpeningSummaryUseCase {
    suspend fun getOpeningSummary(filter: OpeningFilter): OpeningSummary
}
