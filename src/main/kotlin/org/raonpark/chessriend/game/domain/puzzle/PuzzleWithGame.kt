package org.raonpark.chessriend.game.domain.puzzle

import org.raonpark.chessriend.game.domain.Game

/** 출제 화면용 — 퍼즐과 그 퍼즐이 나온 게임(상대·날짜·원본 링크) */
data class PuzzleWithGame(
    val puzzle: Puzzle,
    val game: Game,
)
