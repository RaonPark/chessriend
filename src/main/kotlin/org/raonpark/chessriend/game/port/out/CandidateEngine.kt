package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis

/**
 * 내 실수 퍼즐 생성용 엔진 — 한 장면의 후보 수 여러 개(MultiPV)와 각 수순을 깊게 평가한다.
 *
 * 게임 분석용 [ChessEngine] 풀과 따로 돈다. 장면 하나에 몇 분이 걸릴 수 있어서, 같은 풀을 쓰면 그동안 게임 분석이 느려진다.
 * 깊이·후보 수·시간 상한은 설정(`chess.puzzle.mistake`)에서 정한다.
 */
interface CandidateEngine {
    /** [fen] 장면의 후보 수(1순위부터, 점수는 백 관점). 시간 상한을 넘으면 그때까지 끝난 깊이의 결과 */
    suspend fun analyze(fen: String): CandidateAnalysis
}
