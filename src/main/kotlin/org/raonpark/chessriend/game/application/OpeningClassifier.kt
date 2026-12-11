package org.raonpark.chessriend.game.application

import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.domain.Move
import org.raonpark.chessriend.game.domain.Opening
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.OpeningBook
import org.springframework.stereotype.Component

/**
 * 기보를 오프닝 표에 대어 오프닝을 판정한다 — 리체스와 같은 방식.
 *
 * - 수순을 처음부터 재생해 표에 있는 포지션 중 **가장 깊은 것**의 이름을 쓴다.
 * - 포지션으로 비교하므로 수순이 바뀌어 같은 포지션에 닿아도(트랜스포지션) 같은 이름이 된다.
 * - 가져온 게임은 수마다 FEN 이 비어 있으므로(클라이언트가 채우지 않음) 저장된 FEN 대신 SAN 을 재생한다.
 * - 한 포지션도 맞지 않으면(수가 없음·비표준 시작) 플랫폼이 준 원래 오프닝을 그대로 둔다.
 */
@Component
class OpeningClassifier(
    private val chessRules: ChessRules,
    private val openingBook: OpeningBook,
) {

    fun classify(moves: List<Move>, fallback: Opening?): Opening? {
        if (moves.isEmpty()) return fallback
        val fens = chessRules.reconstructFens(moves.map { it.san })
        return fens.asReversed().firstNotNullOfOrNull(openingBook::lookup) ?: fallback
    }

    /** [game] 의 오프닝을 표 판정 결과로 바꾼 사본 */
    fun classify(game: Game): Game = game.copy(opening = classify(game.moves, game.opening))
}
