package org.raonpark.chessriend.game.domain.puzzle

/**
 * 퍼즐을 찾는 방식 (리체스 generator.py 의 두 갈래).
 *
 * - [MATE]: 15수 안 메이트가 보이는 장면. 내 차례마다 유일수여야 하고 메이트로 끝난다 (`cook_mate`)
 * - [ADVANTAGE]: 크게 유리해진 장면. 유일수인 동안 이어 가고, 유일수가 아닌 내 차례 직전에서 끝난다 (`cook_advantage`)
 */
enum class PuzzleKind {
    MATE,
    ADVANTAGE,
}
