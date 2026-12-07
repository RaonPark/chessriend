package org.raonpark.chessriend.game.adapter.out.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.RAY_TYPES
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.absolutePinLine
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.attackedOpponentPieces
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.attackers
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.attacks
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.between
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.checkers
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.isHanging
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.isInBadSpot
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.isTrapped
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.materialDiff
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.squares
import org.raonpark.chessriend.game.adapter.out.chess.Geometry.value
import org.raonpark.chessriend.game.domain.puzzle.PuzzleRules
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.port.out.PuzzleThemeTagger
import org.raonpark.chessriend.game.port.out.ZugzwangProbe
import org.springframework.stereotype.Component

private val log = KotlinLogging.logger {}

/**
 * chesslib 기반 퍼즐 테마 판정. 규칙은 리체스 퍼즐 태거(lichess-puzzler `tagger/cook.py`)를 옮겼고,
 * 리체스에 없는 상대 핀(relative pin)만 직접 정의했다.
 *
 * 라인 인덱스: `0` = 상대 실수, 홀수 = 내 수, 짝수(≥2) = 상대 응수. 대부분의 테마는 "수 → 응수 → 회수"
 * 패턴이라 두 번째 내 수부터 본다. 휴리스틱이므로 놓치는 테마는 있어도, 엉뚱한 테마가 붙지 않도록 보수적으로 판정한다.
 */
@Component
class ChesslibPuzzleThemeTagger : PuzzleThemeTagger {

    override fun tag(fenBeforeLastMove: String, lastMove: String, solution: List<String>): Set<PuzzleTheme> {
        val line = try {
            PuzzleLine.of(fenBeforeLastMove, listOf(lastMove) + solution)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.debug(e) { "퍼즐 라인 재생 실패: fen=$fenBeforeLastMove" }
            null
        } ?: return emptySet()

        return RULES.filter { (_, rule) -> rule(line) }.map { (theme, _) -> theme }.toSet()
    }

    override fun zugzwangProbes(fen: String, solution: List<String>): List<ZugzwangProbe> {
        val line = try {
            // 시작 포지션 앞의 상대 수가 없으므로 첫 수부터 내 수: 짝수 인덱스가 내 수
            PuzzleLine.of(fen, solution)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.debug(e) { "퍼즐 라인 재생 실패: fen=$fen" }
            null
        } ?: return emptyList()

        return solution.indices.filter { it % 2 == 0 }.mapNotNull { i ->
            val board = line.after(i)
            if (board.isKingAttacked) return@mapNotNull null
            val legalMoves = board.legalMoves().size
            if (legalMoves == 0 || legalMoves > PuzzleRules.ZUGZWANG_MAX_LEGAL_MOVES) return@mapNotNull null
            val passed = board.copy().apply { doNullMove() }
            ZugzwangProbe(fen = board.fen, passedFen = passed.fen)
        }
    }

    companion object {
        private val RULES: List<Pair<PuzzleTheme, (PuzzleLine) -> Boolean>> = listOf(
            PuzzleTheme.CHECKMATE to ::checkmate,
            PuzzleTheme.DOUBLE_CHECK to ::doubleCheck,
            PuzzleTheme.DISCOVERED_CHECK to ::discoveredCheck,
            PuzzleTheme.DISCOVERED_ATTACK to ::discoveredAttack,
            PuzzleTheme.FORK to ::fork,
            PuzzleTheme.HANGING_PIECE to ::hangingPiece,
            PuzzleTheme.ABSOLUTE_PIN to ::absolutePin,
            PuzzleTheme.RELATIVE_PIN to ::relativePin,
            PuzzleTheme.SKEWER to ::skewer,
            PuzzleTheme.X_RAY to ::xRay,
            PuzzleTheme.TRAPPED_PIECE to ::trappedPiece,
            PuzzleTheme.ATTRACTION to ::attraction,
            PuzzleTheme.DEFLECTION to ::deflection,
            PuzzleTheme.CLEARANCE to ::clearance,
            PuzzleTheme.INTERFERENCE to ::interference,
            PuzzleTheme.INTERMEZZO to ::intermezzo,
            PuzzleTheme.QUIET_MOVE to ::quietMove,
        )

        /** 첫 수 다음의 내 수들 (응수를 받아 마무리하는 수) */
        private fun PuzzleLine.followUpIndices(): List<Int> = playerIndices.drop(1)

        private fun Long.has(square: Square): Boolean = this and square.bitboard != 0L

        private fun opponentPieces(board: Board, pov: Side): List<Pair<Piece, Square>> =
            squares(board.getBitboard(pov.flip())).map { board.getPiece(it) to it }

        internal fun checkmate(line: PuzzleLine): Boolean = line.final().isMated

        /** 내 수로 두 기물이 동시에 체크 */
        internal fun doubleCheck(line: PuzzleLine): Boolean =
            line.playerIndices.any { checkers(line.after(it)).size > 1 }

        /**
         * 체크한 기물 중 방금 움직인 기물이 아닌 것이 있음 (캐슬링으로 룩이 체크하는 경우 제외).
         * 더블 체크도 뒤에 있던 기물의 체크를 포함하므로 디스커버드 체크로 본다.
         */
        internal fun discoveredCheck(line: PuzzleLine): Boolean =
            line.playerIndices.any { i ->
                if (line.isCastling(i)) return@any false
                checkers(line.after(i)).any { it != line.moves[i].to }
            }

        /**
         * 디스커버드 체크이거나: 내 수가 비켜선 줄을 따라 다음 내 수에서 원거리 기물이 잡는다.
         * (상대가 바로 그 칸으로 와서 잡은 것을 되잡는 경우는 제외)
         */
        internal fun discoveredAttack(line: PuzzleLine): Boolean {
            if (discoveredCheck(line)) return true
            for (i in line.followUpIndices()) {
                if (!line.isCapture(i)) continue
                val move = line.moves[i]
                if (line.moves[i - 1].to == move.to) return false
                val previous = line.moves[i - 2]
                if (previous.from in between(move.from, move.to) &&
                    move.to != previous.to &&
                    move.from != previous.to &&
                    !line.isCastling(i - 2)
                ) {
                    return true
                }
            }
            return false
        }

        /**
         * 킹이 아닌 기물이, 잡히지 않는 자리에서, 폰이 아닌 목표 둘 이상을 동시에 노린다.
         * 목표 = 더 비싼 기물(킹 포함)이거나, 안 지켜지고 내 기물을 되받아칠 수 없는 기물.
         * 포크 뒤 회수까지 보려고 마지막 내 수는 제외.
         */
        internal fun fork(line: PuzzleLine): Boolean =
            line.playerIndices.dropLast(1).any { i ->
                val movedType = line.movedType(i)
                if (movedType == PieceType.KING) return@any false
                val board = line.after(i)
                val to = line.moves[i].to
                if (isInBadSpot(board, to)) return@any false
                val counterAttackers = attackers(board, to, line.pov.flip())
                val targets = attackedOpponentPieces(board, to, line.pov).count { (piece, square) ->
                    piece.pieceType != PieceType.PAWN && (
                        value(piece.pieceType) > value(movedType) ||
                            (isHanging(board, piece, square) && square !in counterAttackers)
                        )
                }
                targets > 1
            }

        /**
         * 첫 수가 안 지켜진(폰 아닌) 기물을 잡는다. 상대가 방금 같은 가치 이상을 잡은 것을 되잡는 교환은 제외하고,
         * 라인이 이어지면 그 뒤에도 물질 이득이 유지되어야 한다.
         */
        internal fun hangingPiece(line: PuzzleLine): Boolean {
            val board = line.before(1)
            val to = line.moves[1].to
            val captured = board.getPiece(to)
            if (board.isKingAttacked && (captured == Piece.NONE || captured.pieceType == PieceType.PAWN)) return false
            if (captured == Piece.NONE || captured.pieceType == PieceType.PAWN) return false
            if (!isHanging(board, captured, to)) return false

            val opponentCapture = line.captured(0)
            if (opponentCapture != Piece.NONE &&
                value(opponentCapture.pieceType) >= value(captured.pieceType) &&
                line.moves[0].to == to
            ) {
                return false
            }
            if (line.moves.size < 4) return true
            return materialDiff(line.after(3), line.pov) >= materialDiff(line.after(1), line.pov)
        }

        /**
         * 내 수 직후 상대 기물이 킹에 핀되어 (1) 핀 줄 위의 더 싼 내 기물에게 공격받거나 안 지켜진 채 도망칠 수 없고,
         * 또는 (2) 핀 때문에 내 비싼/안 지켜진 기물을 잡지 못한다. (리체스 pin_prevents_escape / pin_prevents_attack)
         */
        internal fun absolutePin(line: PuzzleLine): Boolean =
            line.playerIndices.any { i ->
                val board = line.after(i)
                opponentPieces(board, line.pov).any { (piece, square) ->
                    val pinLine = absolutePinLine(board, square) ?: return@any false
                    pinPreventsEscape(board, piece, square, pinLine, line.pov) ||
                        pinPreventsAttack(board, piece, square, pinLine, line.pov)
                }
            }

        private fun pinPreventsEscape(board: Board, pinned: Piece, square: Square, pinLine: Set<Square>, pov: Side): Boolean =
            attackers(board, square, pov).filter { it in pinLine }.any { attackerSquare ->
                val attacker = board.getPiece(attackerSquare)
                if (value(pinned.pieceType) > value(attacker.pieceType)) return@any true
                isHanging(board, pinned, square) &&
                    !board.squareAttackedBy(attackerSquare, pov.flip()).has(square) &&
                    board.pseudoLegalMoves().any { it.from == square && it.to !in pinLine }
            }

        private fun pinPreventsAttack(board: Board, pinned: Piece, square: Square, pinLine: Set<Square>, pov: Side): Boolean =
            squares(attacks(board, square)).any { target ->
                val attacked = board.getPiece(target)
                attacked != Piece.NONE && attacked.pieceSide == pov && target !in pinLine && (
                    value(attacked.pieceType) > value(pinned.pieceType) || isHanging(board, attacked, target)
                    )
            }

        /**
         * 상대 핀 (리체스에 없어 직접 정의): 내 원거리 기물 R → 상대 기물 P → 그 뒤 더 비싼 상대 기물 V(킹 제외).
         * P 가 비키면 V 를 잃어야 하고(V 가 R 보다 비싸거나 안 지켜짐), 다음 중 하나여야 퍼즐의 핵심으로 본다.
         * - 이 수로 핀을 걸었고, P 가 R 보다 비싸거나 안 지켜져 그대로 잃게 됨
         * - 이후 내 수가 핀된 P 를 잡음 (핀된 기물을 더 공격해 따냄)
         */
        internal fun relativePin(line: PuzzleLine): Boolean =
            line.playerIndices.any { i ->
                val board = line.after(i)
                squares(board.getBitboard(line.pov)).any { pinnerSquare ->
                    val pinner = board.getPiece(pinnerSquare)
                    if (pinner.pieceType !in RAY_TYPES) return@any false
                    attackedOpponentPieces(board, pinnerSquare, line.pov).any { (pinned, pinnedSquare) ->
                        if (pinned.pieceType == PieceType.KING) return@any false
                        val behindSquare = Geometry.firstPieceBeyond(board, pinnerSquare, pinnedSquare)
                            ?: return@any false
                        val behind = board.getPiece(behindSquare)
                        if (behind.pieceSide == line.pov || behind.pieceType == PieceType.KING) return@any false
                        if (value(behind.pieceType) <= value(pinned.pieceType)) return@any false
                        val losesBehind = value(behind.pieceType) > value(pinner.pieceType) ||
                            isHanging(board, behind, behindSquare)
                        if (!losesBehind) return@any false

                        val createdNow = line.moves[i].to == pinnerSquare &&
                            (value(pinned.pieceType) > value(pinner.pieceType) || isHanging(board, pinned, pinnedSquare))
                        val wonLater = line.playerIndices.any { j -> j > i && line.moves[j].to == pinnedSquare }
                        createdNow || wonLater
                    }
                }
            }

        /**
         * 내 원거리 기물이 공격한 비싼 기물이 비키자, 그 줄 뒤의 기물을 잡는다 (잡힌 기물은 나쁜 자리, 메이트 제외).
         */
        internal fun skewer(line: PuzzleLine): Boolean {
            for (i in line.followUpIndices()) {
                val move = line.moves[i]
                val capture = line.before(i).getPiece(move.to)
                if (capture == Piece.NONE || line.movedType(i) !in RAY_TYPES || line.after(i).isMated) continue
                val opponentMove = line.moves[i - 1]
                if (opponentMove.to == move.to || opponentMove.from !in between(move.from, move.to)) continue
                if (value(line.movedType(i - 1)) > value(capture.pieceType) && isInBadSpot(line.before(i), move.to)) {
                    return true
                }
            }
            return false
        }

        /** 내가 잡고, 상대가 되잡고, 내가 그 상대 기물 **너머**에서 다시 잡는다 (상대 기물을 꿰뚫어 지키던 칸) */
        internal fun xRay(line: PuzzleLine): Boolean {
            for (i in line.followUpIndices()) {
                if (!line.isCapture(i)) continue
                val opponentMove = line.moves[i - 1]
                if (opponentMove.to != line.moves[i].to || line.movedType(i - 1) == PieceType.KING) continue
                if (line.moves[i - 2].to != opponentMove.to) continue
                if (opponentMove.from in between(line.moves[i].from, line.moves[i].to)) return true
            }
            return false
        }

        /** 상대 응수 직전, 내가 잡은 (폰 아닌) 기물이 갇혀 있었다 */
        internal fun trappedPiece(line: PuzzleLine): Boolean {
            for (i in line.followUpIndices()) {
                var square = line.moves[i].to
                val captured = line.before(i).getPiece(square)
                if (captured == Piece.NONE || captured.pieceType == PieceType.PAWN) continue
                // 갇힌 기물이 마지막으로 도망친 칸에서 잡혔다면 원래 칸 기준으로 본다
                if (line.moves[i - 1].to == square) square = line.moves[i - 1].from
                if (isTrapped(line.before(i - 1), square)) return true
            }
            return false
        }

        /**
         * 유인(디코이): 내 기물이 간 칸에서 상대 킹/퀸/룩이 잡게 만든 뒤, 그 칸을 공격(킹이면 체크)하고
         * 킹이 아니면 그 칸에서 결국 잡는다.
         */
        internal fun attraction(line: PuzzleLine): Boolean {
            for (i in line.playerIndices) {
                val target = line.moves[i].to
                val reply = i + 1
                if (reply > line.lastIndex || line.moves[reply].to != target) continue
                val attracted = line.movedType(reply)
                if (attracted !in ATTRACTED_TYPES) continue
                val next = i + 2
                if (next > line.lastIndex) continue
                if (line.moves[next].to !in attackers(line.after(next), target, line.pov)) continue
                if (attracted == PieceType.KING) return true
                val finishing = i + 4
                if (finishing <= line.lastIndex && line.moves[finishing].to == target) return true
            }
            return false
        }

        /**
         * 디플렉션: 직전 내 수(희생 또는 체크)에 상대 기물이 지키던 칸을 떠나 응수하자, 그 칸에서 잡거나 프로모션한다.
         */
        internal fun deflection(line: PuzzleLine): Boolean {
            for (i in line.followUpIndices()) {
                val move = line.moves[i]
                val captured = line.before(i).getPiece(move.to)
                val promotion = line.isPromotion(i)
                if (captured == Piece.NONE && !promotion) continue
                if (captured != Piece.NONE && value(captured.pieceType) < value(line.movedType(i))) continue

                val square = move.to
                val opponentMove = line.moves[i - 1]
                val previousMove = line.moves[i - 2]
                val previousCapture = line.before(i - 2).getPiece(previousMove.to)
                val afterPrevious = line.after(i - 2)
                val defendedBefore = attacks(afterPrevious, opponentMove.from)
                val sacrificedOrChecked = previousCapture == Piece.NONE ||
                    value(previousCapture.pieceType) < value(line.movedType(i - 2))
                val lured = opponentMove.to == previousMove.to || afterPrevious.isKingAttacked
                val wasGuarding = defendedBefore.has(square) || (
                    promotion &&
                        Geometry.fileOf(square) == Geometry.fileOf(opponentMove.from) &&
                        defendedBefore.has(move.from)
                    )
                val noLongerGuarding = !attacks(line.before(i), opponentMove.to).has(square)

                if (sacrificedOrChecked && square != opponentMove.to && square != previousMove.to &&
                    lured && wasGuarding && noLongerGuarding
                ) {
                    return true
                }
            }
            return false
        }

        /**
         * 정리 희생: 직전 내 수로 칸이나 줄을 비우고(그 기물은 희생되거나 잡기가 아니어야), 이번 수에 원거리 기물이
         * 그 칸으로 오거나 그 줄을 지나간다.
         */
        internal fun clearance(line: PuzzleLine): Boolean {
            for (i in line.followUpIndices()) {
                val move = line.moves[i]
                if (line.before(i).getPiece(move.to) != Piece.NONE) continue
                val board = line.after(i)
                if (board.getPiece(move.to).pieceType !in RAY_TYPES) continue
                val previous = line.moves[i - 2]
                if (line.isPromotion(i - 2) || previous.to == move.from || previous.to == move.to) continue
                if (line.before(i).isKingAttacked) continue
                if (board.isKingAttacked && line.movedType(i - 1) == PieceType.KING) continue
                val cleared = previous.from == move.to || previous.from in between(move.from, move.to)
                if (!cleared) continue
                val previousWasQuiet = line.before(i - 2).getPiece(previous.to) == Piece.NONE
                if (previousWasQuiet || isInBadSpot(line.after(i - 2), previous.to)) return true
            }
            return false
        }

        /**
         * 간섭: 상대 원거리 수비 기물과 지키던 기물 사이에 기물이 끼어들어(내 기물, 또는 상대 응수로 상대 기물),
         * 그 기물이 안 지켜진 채 내 수에 잡힌다.
         */
        internal fun interference(line: PuzzleLine): Boolean {
            for (i in line.followUpIndices()) {
                val square = line.moves[i].to
                val board = line.before(i)
                val captured = board.getPiece(square)
                if (captured == Piece.NONE || square == line.moves[i - 1].to) continue
                if (!isHanging(board, captured, square)) continue

                val byMe = rayDefenders(line.before(i - 2), captured, square)
                    .any { defender -> line.moves[i - 2].to in between(square, defender) }
                val byOpponent = rayDefenders(line.before(i - 1), captured, square)
                    .any { defender -> line.moves[i - 1].to in between(square, defender) }
                if (byMe || byOpponent) return true
            }
            return false
        }

        private fun rayDefenders(board: Board, piece: Piece, square: Square): List<Square> =
            attackers(board, square, piece.pieceSide).filter { board.getPiece(it).pieceType in RAY_TYPES }

        /**
         * 사잇수: 상대가 잡은 기물을 바로 되잡을 수 있었는데 다른 수를 먼저 두고, 상대가 그 칸 수비와 무관한 응수를 한 뒤
         * 같은 되잡기를 한다.
         */
        internal fun intermezzo(line: PuzzleLine): Boolean {
            for (i in line.followUpIndices()) {
                if (!line.isCapture(i)) continue
                val square = line.moves[i].to
                val opponentReply = line.moves[i - 1]
                if (opponentReply.from in attackers(line.after(i - 2), square, line.pov.flip())) continue
                if (line.moves[i - 2].to == square) continue
                val earlierOpponent = i - 3
                return line.moves[earlierOpponent].to == square &&
                    line.isCapture(earlierOpponent) &&
                    line.moves[i] in line.before(i - 2).legalMoves()
            }
            return false
        }

        /**
         * 조용한 수: 마지막이 아닌 내 수가 체크도, 체크 피하기도, 잡기도, 새 공격도, 전진 폰 밀기도, 킹 수도 아니다.
         */
        internal fun quietMove(line: PuzzleLine): Boolean =
            line.playerIndices.filter { it != line.lastIndex }.any { i ->
                val after = line.after(i)
                !after.isKingAttacked &&
                    !line.before(i).isKingAttacked &&
                    !line.isCapture(i) &&
                    attackedOpponentPieces(after, line.moves[i].to, line.pov).isEmpty() &&
                    !isAdvancedPawnMove(line, i) &&
                    line.movedType(i) != PieceType.KING
            }

        /** 프로모션이거나 상대 진영 깊숙이(백 6랭크+, 흑 3랭크-) 가는 폰 수 */
        private fun isAdvancedPawnMove(line: PuzzleLine, i: Int): Boolean {
            if (line.isPromotion(i)) return true
            if (line.movedType(i) != PieceType.PAWN) return false
            val rank = Geometry.rankOf(line.moves[i].to)
            return if (line.pov == Side.WHITE) rank > 4 else rank < 3
        }

        private val ATTRACTED_TYPES = setOf(PieceType.KING, PieceType.QUEEN, PieceType.ROOK)
    }
}
