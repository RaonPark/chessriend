package org.raonpark.chessriend.game.domain.puzzle

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.analysis.GamePhase
import java.time.Instant

/**
 * 퍼즐 풀이 기록 — 결과가 정해지는 순간(첫 오답·정답 보기·한 번에 풂) 남긴다. 방문자·퍼즐당 첫 기록만 남는다.
 * 수를 틀리지 않고 건너뛴 퍼즐은 기록하지 않아 다시 나올 수 있다.
 *
 * @property hintUsed 힌트를 봤는지 (정답이어도 "힌트 사용"으로 표시)
 */
data class PuzzleAttempt(
    val visitorId: VisitorId,
    val puzzleId: Long,
    val outcome: PuzzleOutcome,
    val hintUsed: Boolean,
    val attemptedAt: Instant,
)

/** 퍼즐 결과 — 한 번에 풀어야만 정답이다 (리체스 방식) */
enum class PuzzleOutcome {
    /** 틀린 수 없이 끝까지 풀었다 (힌트를 썼을 수는 있다) */
    SOLVED,

    /** 수를 한 번이라도 틀렸다 — 그 뒤 정답을 찾았거나 정답을 봤어도 실패 */
    FAILED,

    /** 틀리지 않았지만 "정답 보기"로 정답을 봤다 */
    REVEALED,
}

/** 퍼즐 수 — 전체와, 방문자가 아직 안 푼 것 */
data class PuzzleCount(val total: Long, val remaining: Long) {
    init {
        require(remaining in 0..total) { "remaining must be within 0..total: $remaining / $total" }
    }
}

/**
 * 퍼즐을 고르고 세는 범위 — 종류와 그 종류의 필터.
 * @property theme 전술 퍼즐 테마
 * @property classification 내 실수 퍼즐: 실전에서 둔 내 수의 분류("mistake" | "blunder")
 * @property phase 내 실수 퍼즐: 장면 단계
 */
data class PuzzleScope(
    val mode: PuzzleMode = PuzzleMode.TACTIC,
    val theme: PuzzleTheme? = null,
    val classification: String? = null,
    val phase: GamePhase? = null,
) {
    init {
        require(theme == null || mode == PuzzleMode.TACTIC) { "theme is only for tactic puzzles" }
        require(classification == null || mode == PuzzleMode.MISTAKE) { "classification is only for mistake puzzles" }
        require(phase == null || mode == PuzzleMode.MISTAKE) { "phase is only for mistake puzzles" }
        require(classification == null || MistakePuzzleRules.isTarget(classification)) {
            "Unexpected classification: $classification"
        }
    }
}

/**
 * 퍼즐 출제 조건.
 * @property excludeId 고르지 않을 퍼즐(보통 직전 퍼즐)
 * @property unsolvedBy 이 방문자가 끝낸 퍼즐은 뺀다. null 이면 빼지 않는다("푼 퍼즐 다시 풀기"·방문자 모름)
 */
data class PuzzleFilter(
    val scope: PuzzleScope = PuzzleScope(),
    val excludeId: Long? = null,
    val unsolvedBy: VisitorId? = null,
)

/** 내 실수 퍼즐 수 — 전체, 내 수 분류별("mistake" | "blunder"), 장면 단계별. 퍼즐이 없는 칸은 0 */
data class MistakePuzzleCounts(
    val total: PuzzleCount,
    val byClassification: Map<String, PuzzleCount>,
    val byPhase: Map<GamePhase, PuzzleCount>,
)
