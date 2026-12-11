package org.raonpark.chessriend.game.port.out

import org.raonpark.chessriend.game.domain.Opening

/**
 * 오프닝 표 포트 — 포지션(FEN)으로 이름 붙은 오프닝을 찾는다.
 * 구현은 adapter/out/chess/LichessOpeningBook (리체스 공개 오프닝 표, CC0).
 */
interface OpeningBook {
    /**
     * [fen] 포지션이 표에 있는 라인의 끝 포지션이면 그 오프닝, 아니면 null.
     * 기물 배치·차례·캐슬링 권리만 비교한다(앙파상 칸·수 카운터는 FEN 출처마다 표기가 달라 뺀다).
     */
    fun lookup(fen: String): Opening?
}
