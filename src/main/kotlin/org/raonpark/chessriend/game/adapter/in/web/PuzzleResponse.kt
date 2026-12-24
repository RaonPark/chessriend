package org.raonpark.chessriend.game.adapter.`in`.web

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleCounts
import org.raonpark.chessriend.game.domain.puzzle.PuzzleAttempt
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleOutcome
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.domain.puzzle.PuzzleWithGame
import java.time.Instant

data class RandomPuzzleResponse(
    /** 낼 퍼즐이 없으면 null — 퍼즐이 아예 없거나(totalCount 0), 다 풀었거나(remainingCount 0) */
    val puzzle: PuzzleResponse?,
    /** 저장된 퍼즐 수 (테마를 골랐으면 그 테마 퍼즐 수) */
    val totalCount: Long,
    /** 그중 이 방문자가 아직 안 푼 수 */
    val remainingCount: Long,
)

/**
 * 퍼즐 하나. 종류([mode])마다 쓰는 필드가 다르다 — 내 실수 퍼즐 전용 필드는 전술 퍼즐에서 null 또는 빈 목록.
 */
data class PuzzleResponse(
    val id: String,
    /** 퍼즐 종류 — TACTIC | MISTAKE */
    val mode: String,
    /** 시작 포지션 (내 차례). 전술: 상대 실수 직후 / 내 실수: 내 실수 직전 */
    val fen: String,
    /** 푸는 쪽 — WHITE | BLACK (보드 방향) */
    val color: String,
    /** 시작 포지션 직전 상대의 수 (UCI / SAN). 전술 퍼즐에서는 상대의 실수 */
    val lastMove: String,
    val lastMoveSan: String,
    /** 전술: 상대 실수 분류 — mistake | blunder. 내 실수 퍼즐은 null */
    val opponentClassification: String?,
    /** 정답 UCI 수열. 전술: 내 수 → 상대 응수 → … → 내 수 (짝수 인덱스가 내 수) / 내 실수: 최선수 한 수 */
    val solution: List<String>,
    /** 실전에서 내가 둔 수 (SAN) */
    val playedSan: String,
    /** 실전에서 정답을 찾았는지 (내 실수 퍼즐은 늘 false) */
    val foundInGame: Boolean,
    /** 전술 테마 (PuzzleTheme 이름, 선언 순서). 풀고 나서 공개. 내 실수 퍼즐은 빈 목록 */
    val themes: List<String>,
    /** 실전에서 둔 내 수의 메인라인 인덱스 (0-based ply) — 원본 게임의 그 자리로 이동용 */
    val moveIndex: Int,
    /** 실전에서 둔 내 수의 수번 (예: 23...f4 의 23) */
    val moveNumber: Int,
    /** 퍼즐 순간까지의 게임 수순 (SAN, 첫 수부터 시작 포지션 직전 상대의 수까지) — 기보 표시용 */
    val history: List<String>,
    /** 내 실수: 실전에서 둔 내 수의 분류 — mistake | blunder (실전 수 칸 위 ?·?? 표시). 전술은 null */
    val playedClassification: String?,
    /** 내 실수: 장면 단계 — OPENING | MIDDLEGAME | ENDGAME. 전술은 null */
    val phase: String?,
    /** 내 실수: 「더 좋은 수가 있습니다」로 되돌릴 수 (UCI). 전술은 빈 목록 */
    val goodMoves: List<String>,
    /** 내 실수: 최선수부터 이어지는 엔진 수순 (UCI) — 풀고 난 뒤 기보·원본 게임 변형선용. 전술은 빈 목록 */
    val bestLine: List<String>,
    /** 내 실수: 최선수의 평가 (백 기준) — 결과 카드 숫자. 전술은 null */
    val answerEval: EvalScoreDto?,
    val game: PuzzleGameResponse,
) {
    companion object {
        fun from(item: PuzzleWithGame): PuzzleResponse {
            val (puzzle, game) = item
            val opponentColor = puzzle.color.opposite()
            return PuzzleResponse(
                id = requireNotNull(puzzle.id) { "Puzzle id required" }.toString(),
                mode = puzzle.mode.name,
                fen = puzzle.fen,
                color = puzzle.color.name,
                lastMove = puzzle.lastMove,
                lastMoveSan = puzzle.lastMoveSan,
                opponentClassification = puzzle.opponentClassification,
                solution = puzzle.solution,
                playedSan = puzzle.playedSan,
                foundInGame = puzzle.foundInGame,
                themes = puzzle.themes.sortedBy { it.ordinal }.map { it.name },
                moveIndex = puzzle.moveIndex,
                moveNumber = puzzle.moveIndex / 2 + 1,
                history = game.moves.take(puzzle.moveIndex).map { it.san },
                playedClassification = puzzle.playedClassification,
                phase = puzzle.phase?.name,
                goodMoves = puzzle.goodMoves,
                bestLine = puzzle.bestLine,
                answerEval = puzzle.answer?.let { EvalScoreDto.from(it.score) },
                game = PuzzleGameResponse(
                    id = requireNotNull(game.id) { "Game id required" }.toString(),
                    source = game.source.name,
                    opponent = game.players.byColor(opponentColor).let { PlayerResponse(it.name, it.rating) },
                    timeCategory = game.timeControl.category.name,
                    playedAt = game.playedAt,
                    nickname = game.note.nickname,
                ),
            )
        }
    }
}

/** 퍼즐이 나온 게임 — 출제 화면의 "누구와의 게임" 안내용 */
data class PuzzleGameResponse(
    val id: String,
    val source: String,
    val opponent: PlayerResponse,
    val timeCategory: String,
    val playedAt: Instant,
    val nickname: String?,
)

data class PuzzleThemeCountsResponse(
    /** 저장된 전체 퍼즐 수 */
    val totalCount: Long,
    /** 그중 이 방문자가 아직 안 푼 수 */
    val remainingCount: Long,
    /** 모든 테마의 퍼즐 수 (PuzzleTheme 선언 순서, 없는 테마는 0) */
    val themes: List<PuzzleThemeCount>,
) {
    companion object {
        fun from(total: PuzzleCount, counts: Map<PuzzleTheme, PuzzleCount>): PuzzleThemeCountsResponse =
            PuzzleThemeCountsResponse(
                totalCount = total.total,
                remainingCount = total.remaining,
                themes = PuzzleTheme.entries.map {
                    val count = counts[it] ?: PuzzleCount(total = 0, remaining = 0)
                    PuzzleThemeCount(theme = it.name, count = count.total, remaining = count.remaining)
                },
            )
    }
}

/** 테마 하나의 퍼즐 수 — 전체([count])와 방문자가 안 푼 수([remaining]) */
data class PuzzleThemeCount(val theme: String, val count: Long, val remaining: Long)

data class MistakePuzzleCountsResponse(
    /** 저장된 내 실수 퍼즐 수 */
    val totalCount: Long,
    /** 그중 이 방문자가 아직 안 푼 수 */
    val remainingCount: Long,
    /** 내 수 분류별 (blunder, mistake 순, 없으면 0) */
    val classifications: List<MistakeClassificationCount>,
    /** 장면 단계별 (OPENING, MIDDLEGAME, ENDGAME 순, 없으면 0) */
    val phases: List<GamePhaseCount>,
) {
    companion object {
        fun from(counts: MistakePuzzleCounts): MistakePuzzleCountsResponse = MistakePuzzleCountsResponse(
            totalCount = counts.total.total,
            remainingCount = counts.total.remaining,
            classifications = counts.byClassification.map { (classification, count) ->
                MistakeClassificationCount(classification = classification, count = count.total, remaining = count.remaining)
            },
            phases = counts.byPhase.map { (phase, count) ->
                GamePhaseCount(phase = phase.name, count = count.total, remaining = count.remaining)
            },
        )
    }
}

/** 내 수 분류 하나(mistake | blunder)의 내 실수 퍼즐 수 */
data class MistakeClassificationCount(val classification: String, val count: Long, val remaining: Long)

/** 장면 단계 하나(OPENING | MIDDLEGAME | ENDGAME)의 내 실수 퍼즐 수 */
data class GamePhaseCount(val phase: String, val count: Long, val remaining: Long)

/** 퍼즐 결과 기록 요청 */
data class PuzzleAttemptRequest(
    /** SOLVED(한 번에 풂) | FAILED(틀림) | REVEALED(정답 보기) */
    val outcome: String,
    val hintUsed: Boolean = false,
) {
    fun toDomain(puzzleId: Long, visitorId: VisitorId, now: Instant): PuzzleAttempt = PuzzleAttempt(
        visitorId = visitorId,
        puzzleId = puzzleId,
        outcome = PuzzleOutcome.entries.find { it.name == outcome.trim().uppercase() }
            ?: throw IllegalArgumentException("알 수 없는 퍼즐 결과입니다: $outcome"),
        hintUsed = hintUsed,
        attemptedAt = now,
    )
}
