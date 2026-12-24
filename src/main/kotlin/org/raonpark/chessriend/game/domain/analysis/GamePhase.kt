package org.raonpark.chessriend.game.domain.analysis

/** 게임 단계 — 내 실수 퍼즐의 「장면별」 구분 */
enum class GamePhase {
    OPENING,
    MIDDLEGAME,
    ENDGAME,
}

/**
 * 게임을 오프닝·미들게임·엔드게임으로 나눈다.
 *
 * 리체스 scalachess `Divider.scala`를 옮겼다 (MIT License, Copyright (c) 2012-2014 Thibault Duplessis).
 * 장면을 처음부터 따라가며
 * - 미들게임: 퀸·룩·마이너 기물이 합쳐 10개 이하이거나, 뒷줄이 듬성하거나(어느 한쪽 1·8랭크 자기 기물 4개 미만),
 *   섞임 점수([mixedness])가 150을 넘는 첫 장면
 * - 엔드게임: 미들게임이 있을 때만, 퀸·룩·마이너 기물이 합쳐 6개 이하인 첫 장면
 * - 미들게임 시작이 엔드게임 시작보다 늦지 않으면 미들게임은 없다(오프닝에서 바로 엔드게임)
 *
 * 한번 넘어간 단계로는 돌아가지 않는다.
 */
object GamePhaseDivider {
    private const val MIDDLEGAME_MAX_PIECES = 10
    private const val ENDGAME_MAX_PIECES = 6
    private const val BACKRANK_MIN_PIECES = 4
    private const val MIXEDNESS_THRESHOLD = 150

    /** 단계 경계 — 미들게임·엔드게임이 시작하는 장면 인덱스(없으면 null) */
    data class Division(val middle: Int?, val end: Int?) {
        fun phaseAt(index: Int): GamePhase = when {
            end != null && index >= end -> GamePhase.ENDGAME
            middle != null && index >= middle -> GamePhase.MIDDLEGAME
            else -> GamePhase.OPENING
        }
    }

    /** [fens] 는 첫 장면부터 순서대로의 FEN(기물 배치 필드만 읽는다) */
    fun divide(fens: List<String>): Division {
        val boards = fens.map(::parseBoard)
        val middle = boards.indexOfFirst {
            majorsAndMinors(it) <= MIDDLEGAME_MAX_PIECES || backrankSparse(it) || mixedness(it) > MIXEDNESS_THRESHOLD
        }.takeIf { it >= 0 }
        val end = if (middle != null) {
            boards.indexOfFirst { majorsAndMinors(it) <= ENDGAME_MAX_PIECES }.takeIf { it >= 0 }
        } else {
            null
        }
        return Division(middle = middle?.takeIf { m -> end == null || m < end }, end = end)
    }

    /** 8×8 보드. `[rank][file]`, rank 0 = 1랭크. 빈 칸은 null, 백은 대문자 */
    private fun parseBoard(fen: String): Array<Array<Char?>> {
        val board = Array(8) { arrayOfNulls<Char>(8) }
        val placement = fen.trim().substringBefore(' ')
        placement.split('/').forEachIndexed { row, rankText ->
            val rank = 7 - row
            var file = 0
            for (c in rankText) {
                if (c.isDigit()) {
                    file += c.digitToInt()
                } else {
                    if (rank in 0..7 && file in 0..7) board[rank][file] = c
                    file++
                }
            }
        }
        return board
    }

    private fun majorsAndMinors(board: Array<Array<Char?>>): Int =
        board.sumOf { rank -> rank.count { it != null && it.lowercaseChar() !in "kp" } }

    /** 기물이 전개되면 뒷줄이 듬성해진다 */
    private fun backrankSparse(board: Array<Array<Char?>>): Boolean =
        board[0].count { it != null && it.isUpperCase() } < BACKRANK_MIN_PIECES ||
            board[7].count { it != null && it.isLowerCase() } < BACKRANK_MIN_PIECES

    /** 2×2 칸 49곳마다 백·흑 기물 수로 점수를 매겨 더한다 — 양쪽 기물이 맞물릴수록 크다 */
    private fun mixedness(board: Array<Array<Char?>>): Int {
        var acc = 0
        for (y in 0..6) {
            for (x in 0..6) {
                var white = 0
                var black = 0
                for (dy in 0..1) for (dx in 0..1) {
                    val piece = board[y + dy][x + dx] ?: continue
                    if (piece.isUpperCase()) white++ else black++
                }
                acc += score(y + 1, white, black)
            }
        }
        return acc
    }

    private fun score(y: Int, white: Int, black: Int): Int = when (white) {
        0 -> when (black) {
            1 -> 1 + y
            2 -> if (y < 6) 2 + (6 - y) else 0
            3 -> if (y < 7) 3 + (7 - y) else 0
            4 -> if (y < 7) 3 + (7 - y) else 0
            else -> 0
        }
        1 -> when (black) {
            0 -> 1 + (8 - y)
            1 -> 5 + kotlin.math.abs(4 - y)
            2 -> 4 + (7 - y)
            3 -> 5 + (7 - y)
            else -> 0
        }
        2 -> when (black) {
            0 -> if (y > 2) 2 + (y - 2) else 0
            1 -> 4 + (y - 1)
            2 -> 7
            else -> 0
        }
        3 -> when (black) {
            0 -> if (y > 1) 3 + (y - 1) else 0
            1 -> 5 + (y - 1)
            else -> 0
        }
        4 -> when (black) {
            0 -> if (y > 1) 3 + (y - 1) else 0 // 1랭크에 모인 4개는 0
            else -> 0
        }
        else -> 0
    }
}
