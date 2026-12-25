package org.raonpark.chessriend.game.domain.puzzle

/**
 * 퍼즐 종류 — 화면의 「전술 | 내 실수」.
 *
 * - [TACTIC]: 상대가 실수한 직후, 내가 유리해지는 전술 기회가 있던 장면 ([PuzzleRules])
 * - [MISTAKE]: 내가 실수·블런더를 둔 장면. 그 수 대신 엔진 최선수를 찾는다 ([MistakePuzzleRules])
 */
enum class PuzzleMode {
    TACTIC,
    MISTAKE,
}
