package org.raonpark.chessriend.game.adapter.out.chess

import com.github.bhlangonijr.chesslib.Bitboard
import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import kotlin.math.abs
import kotlin.math.sign

/**
 * 테마 판정용 퍼즐 라인. `moves[0]` = 상대의 실수, 이후 내 수(홀수 인덱스)와 상대 수(짝수 인덱스)가 번갈아 온다.
 * `boards[i]` = `moves[i]` 를 두기 **직전** 포지션 (`boards.size == moves.size + 1`). 판정 함수는 보드를 바꾸지 않는다.
 */
internal class PuzzleLine private constructor(
    /** 퍼즐을 푸는 쪽 */
    val pov: Side,
    val moves: List<Move>,
    private val boards: List<Board>,
) {
    /** 내 수 인덱스 (1, 3, 5, …) */
    val playerIndices: List<Int> = moves.indices.filter { it % 2 == 1 }
    val lastIndex: Int get() = moves.lastIndex

    /** `moves[i]` 직전 포지션 (복사본) */
    fun before(i: Int): Board = boards[i].copy()

    /** `moves[i]` 직후 포지션 (복사본) */
    fun after(i: Int): Board = boards[i + 1].copy()

    fun final(): Board = boards.last().copy()

    /** `moves[i]` 로 움직인 기물 종류 — 수를 둔 **뒤** 도착 칸 기준(프로모션이면 승격된 기물, 리체스와 같음) */
    fun movedType(i: Int): PieceType = boards[i + 1].getPiece(moves[i].to).pieceType

    /** `moves[i]` 가 잡은 기물 (앙파상은 폰). 잡지 않았으면 [Piece.NONE] */
    fun captured(i: Int): Piece {
        val move = moves[i]
        val onTarget = boards[i].getPiece(move.to)
        if (onTarget != Piece.NONE) return onTarget
        val mover = boards[i].getPiece(move.from)
        val isEnPassant = mover.pieceType == PieceType.PAWN && move.from.file != move.to.file
        return if (isEnPassant) Piece.make(mover.pieceSide.flip(), PieceType.PAWN) else Piece.NONE
    }

    fun isCapture(i: Int): Boolean = captured(i) != Piece.NONE

    fun isPromotion(i: Int): Boolean = moves[i].promotion != Piece.NONE

    fun isCastling(i: Int): Boolean =
        boards[i].getPiece(moves[i].from).pieceType == PieceType.KING &&
            abs(Geometry.fileOf(moves[i].from) - Geometry.fileOf(moves[i].to)) == 2

    companion object {
        /** [fen] 에서 [ucis] 를 차례로 둔 라인. 해석할 수 없거나 불법 수가 있으면 null */
        fun of(fen: String, ucis: List<String>): PuzzleLine? {
            val board = Board().apply { loadFromFen(fen) }
            val pov = board.sideToMove.flip()
            val boards = mutableListOf(board.copy())
            val moves = mutableListOf<Move>()
            for (uci in ucis) {
                val target = uci.trim().lowercase()
                val move = board.legalMoves().firstOrNull { it.toString().lowercase() == target } ?: return null
                board.doMove(move)
                moves += move
                boards += board.copy()
            }
            return PuzzleLine(pov, moves, boards)
        }
    }
}

/** 보드 기하 계산 (리체스 lichess-puzzler `util.py` 대응) */
internal object Geometry {

    private val VALUES: Map<PieceType, Int> = mapOf(
        PieceType.PAWN to 1,
        PieceType.KNIGHT to 3,
        PieceType.BISHOP to 3,
        PieceType.ROOK to 5,
        PieceType.QUEEN to 9,
        PieceType.KING to 99,
    )

    val RAY_TYPES: Set<PieceType> = setOf(PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN)

    /** 기물 가치. 킹은 "가장 비싼 기물"로 99 (비교 전용) */
    fun value(type: PieceType): Int = VALUES[type] ?: 0

    fun squares(bitboard: Long): List<Square> = Bitboard.bbToSquareList(bitboard)

    fun fileOf(square: Square): Int = square.ordinal % 8
    fun rankOf(square: Square): Int = square.ordinal / 8

    /** [a]·[b] 사이 칸(양끝 제외). 같은 줄·대각선이 아니면 빈 목록 */
    fun between(a: Square, b: Square): List<Square> {
        val df = fileOf(b) - fileOf(a)
        val dr = rankOf(b) - rankOf(a)
        if (df == 0 && dr == 0) return emptyList()
        if (df != 0 && dr != 0 && abs(df) != abs(dr)) return emptyList()
        val sf = df.sign
        val sr = dr.sign
        val result = ArrayList<Square>()
        var f = fileOf(a) + sf
        var r = rankOf(a) + sr
        while (f != fileOf(b) || r != rankOf(b)) {
            result += Square.squareAt(r * 8 + f)
            f += sf
            r += sr
        }
        return result
    }

    /** [from] 에서 [to] 방향으로 [to] 너머 첫 번째로 기물이 있는 칸. 없으면 null */
    fun firstPieceBeyond(board: Board, from: Square, to: Square): Square? {
        val sf = (fileOf(to) - fileOf(from)).sign
        val sr = (rankOf(to) - rankOf(from)).sign
        var f = fileOf(to) + sf
        var r = rankOf(to) + sr
        while (f in 0..7 && r in 0..7) {
            val square = Square.squareAt(r * 8 + f)
            if (board.getPiece(square) != Piece.NONE) return square
            f += sf
            r += sr
        }
        return null
    }

    /** [square] 의 기물이 공격하는 칸 */
    fun attacks(board: Board, square: Square): Long {
        val piece = board.getPiece(square)
        val occupancy = board.bitboard
        return when (piece.pieceType) {
            PieceType.PAWN -> Bitboard.getPawnAttacks(piece.pieceSide, square)
            PieceType.KNIGHT -> Bitboard.getKnightAttacks(square, -1L)
            PieceType.BISHOP -> Bitboard.getBishopAttacks(occupancy, square)
            PieceType.ROOK -> Bitboard.getRookAttacks(occupancy, square)
            PieceType.QUEEN -> Bitboard.getQueenAttacks(occupancy, square)
            PieceType.KING -> Bitboard.getKingAttacks(square, -1L)
            else -> 0L
        }
    }

    /** [side] 기물 중 [square] 를 공격하는 칸들 */
    fun attackers(board: Board, square: Square, side: Side): List<Square> =
        squares(board.squareAttackedBy(square, side))

    /** [square] 의 기물이 공격하는 상대([pov] 반대편) 기물들 */
    fun attackedOpponentPieces(board: Board, square: Square, pov: Side): List<Pair<Piece, Square>> =
        squares(attacks(board, square))
            .map { board.getPiece(it) to it }
            .filter { (piece, _) -> piece != Piece.NONE && piece.pieceSide != pov }

    /** 같은 편이 지키는지. 공격하는 상대 원거리 기물 너머로 지키는 X-ray 수비도 인정 */
    fun isDefended(board: Board, piece: Piece, square: Square): Boolean {
        val side = piece.pieceSide
        if (board.squareAttackedBy(square, side) != 0L) return true
        return attackers(board, square, side.flip()).any { attacker ->
            board.getPiece(attacker).pieceType in RAY_TYPES &&
                board.squareAttackedBy(square, side, board.bitboard and attacker.bitboard.inv()) != 0L
        }
    }

    fun isHanging(board: Board, piece: Piece, square: Square): Boolean = !isDefended(board, piece, square)

    /** 킹이 아닌 더 싼 상대 기물에게 잡힐 수 있는지 */
    fun canBeTakenByLowerPiece(board: Board, square: Square): Boolean {
        val piece = board.getPiece(square)
        return attackers(board, square, piece.pieceSide.flip()).any { attacker ->
            val type = board.getPiece(attacker).pieceType
            type != PieceType.KING && value(type) < value(piece.pieceType)
        }
    }

    /** 공격받고 있고, 안 지켜졌거나 더 싼 기물에게 잡힐 수 있는 자리 */
    fun isInBadSpot(board: Board, square: Square): Boolean {
        val piece = board.getPiece(square)
        if (piece == Piece.NONE) return false
        if (attackers(board, square, piece.pieceSide.flip()).isEmpty()) return false
        return isHanging(board, piece, square) || canBeTakenByLowerPiece(board, square)
    }

    /** 킹 외 기물 가치 합의 차이 ([pov] 관점) */
    fun materialDiff(board: Board, pov: Side): Int =
        Square.values().filter { it != Square.NONE }.sumOf { square ->
            val piece = board.getPiece(square)
            if (piece == Piece.NONE || piece.pieceType == PieceType.KING) 0
            else value(piece.pieceType) * if (piece.pieceSide == pov) 1 else -1
        }

    /** 차례인 쪽 킹을 체크하는 기물 칸들 */
    fun checkers(board: Board): List<Square> {
        val side = board.sideToMove
        return attackers(board, board.getKingSquare(side), side.flip())
    }

    /**
     * [square] 기물이 자기 킹에 **절대 핀** 되어 있으면 핀 줄(핀 거는 기물 칸 + 사이 칸), 아니면 null.
     */
    fun absolutePinLine(board: Board, square: Square): Set<Square>? {
        val piece = board.getPiece(square)
        if (piece == Piece.NONE || piece.pieceType == PieceType.KING) return null
        val side = piece.pieceSide
        val king = board.getKingSquare(side)
        val withoutPiece = board.bitboard and square.bitboard.inv()
        for (pinner in squares(board.squareAttackedBy(king, side.flip(), withoutPiece))) {
            if (board.getPiece(pinner).pieceType !in RAY_TYPES) continue
            val line = between(pinner, king)
            if (square in line) return (line + pinner).toSet()
        }
        return null
    }

    /**
     * 기물이 갇혔는지 (차례인 쪽 기준). 이미 나쁜 자리에 있고, 모든 도망 수가 또 나쁜 자리거나
     * 더 싼 기물을 잡는 것뿐이면 갇힌 것.
     */
    fun isTrapped(board: Board, square: Square): Boolean {
        if (board.isKingAttacked) return false
        val piece = board.getPiece(square)
        if (piece == Piece.NONE || piece.pieceSide != board.sideToMove) return false
        if (piece.pieceType == PieceType.PAWN || piece.pieceType == PieceType.KING) return false
        if (absolutePinLine(board, square) != null) return false
        if (!isInBadSpot(board, square)) return false
        for (escape in board.legalMoves().filter { it.from == square }) {
            val capturing = board.getPiece(escape.to)
            if (capturing != Piece.NONE && value(capturing.pieceType) >= value(piece.pieceType)) return false
            val next = board.copy()
            next.doMove(escape)
            if (!isInBadSpot(next, escape.to)) return false
        }
        return true
    }
}

/** 히스토리 없는 보드 복사 (판정 중 수를 두고 되돌려도 원본이 바뀌지 않게) */
internal fun Board.copy(): Board = Board().also { it.loadFromFen(this.fen) }
