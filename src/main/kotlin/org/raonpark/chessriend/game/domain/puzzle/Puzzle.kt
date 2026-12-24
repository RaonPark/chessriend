package org.raonpark.chessriend.game.domain.puzzle

import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.analysis.GamePhase
import java.time.Instant

/**
 * 내 게임에서 만든 퍼즐. 종류([mode])는 둘이다.
 *
 * - [PuzzleMode.TACTIC] 전술 퍼즐: 상대가 실수한 직후, 내가 유리해지는 전술 기회가 있던 장면. 실전에서 찾았든 놓쳤든 저장한다
 * - [PuzzleMode.MISTAKE] 내 실수 퍼즐: 실전에서 내가 실수·블런더를 둔 장면. 그 수 대신 엔진 최선수를 찾는다
 *
 * 게임에 종속되며 게임이 지워지면 함께 지워진다(DB FK CASCADE).
 *
 * @property moveIndex 퍼즐 자리에서 실전에 둔 내 수의 메인라인 인덱스(0-based ply). `game.moves[moveIndex]`
 * @property color 퍼즐을 푸는 쪽(= 소유자 색, 시작 포지션의 차례)
 * @property fen 시작 포지션 — 내 차례
 * @property lastMove 시작 포지션 직전 상대의 수(UCI). 보드 강조용. 전술 퍼즐에서는 상대의 실수
 * @property lastMoveSan 위 수의 SAN
 * @property opponentClassification 전술 퍼즐: 상대 실수의 분류 — "mistake" | "blunder". 내 실수 퍼즐은 null
 * @property solution 정답 수열(UCI). 전술 퍼즐은 내 수 → 상대 응수 → 내 수 … 로 **항상 내 수로 끝난다**(홀수 길이).
 *   내 실수 퍼즐은 최선수 한 수
 * @property playedSan 실전에서 내가 둔 수(SAN)
 * @property foundInGame 실전에서 정답을 찾았는지. 내 실수 퍼즐은 늘 false
 * @property themes 정답 라인의 전술 테마(전술 퍼즐만). 어느 테마에도 안 걸리면 비어 있다
 * @property playedClassification 내 실수 퍼즐: 실전에서 둔 내 수의 분류 — "mistake" | "blunder"
 * @property phase 내 실수 퍼즐: 장면 단계
 * @property candidates 내 실수 퍼즐: 엔진 후보 수와 판정(1순위부터). [CandidateGrade.BEST]는 하나이고 [solution]의 첫 수다
 * @property bestLine 내 실수 퍼즐: 최선수부터 이어지는 엔진 수순(UCI) — 풀고 난 뒤 기보·원본 게임 변형선용
 */
data class Puzzle(
    val id: Long?,
    val gameId: Long,
    val mode: PuzzleMode = PuzzleMode.TACTIC,
    val moveIndex: Int,
    val color: Color,
    val fen: String,
    val lastMove: String,
    val lastMoveSan: String,
    val opponentClassification: String?,
    val solution: List<String>,
    val playedSan: String,
    val foundInGame: Boolean,
    val themes: Set<PuzzleTheme> = emptySet(),
    val playedClassification: String? = null,
    val phase: GamePhase? = null,
    val candidates: List<MistakeCandidate> = emptyList(),
    val bestLine: List<String> = emptyList(),
    val createdAt: Instant,
) {
    init {
        require(solution.isNotEmpty()) { "Puzzle solution must not be empty" }
        when (mode) {
            PuzzleMode.TACTIC -> {
                require(solution.size % 2 == 1) { "Puzzle solution must end with the solver's move: $solution" }
                require(PuzzleRules.isOpportunity(opponentClassification)) {
                    "Unexpected opponent classification: $opponentClassification"
                }
            }
            PuzzleMode.MISTAKE -> {
                require(solution.size == 1) { "Mistake puzzle solution must be a single move: $solution" }
                require(MistakePuzzleRules.isTarget(playedClassification)) {
                    "Unexpected played classification: $playedClassification"
                }
                require(phase != null) { "Mistake puzzle needs a phase" }
                require(candidates.singleOrNull { it.grade == CandidateGrade.BEST }?.move == solution.first()) {
                    "Mistake puzzle needs exactly one best candidate equal to the solution: $candidates"
                }
                require(bestLine.firstOrNull() == solution.first()) { "Best line must start with the solution: $bestLine" }
                require(!foundInGame) { "A mistake puzzle cannot be found in the game" }
                require(themes.isEmpty()) { "Mistake puzzles have no themes" }
            }
        }
    }

    /** 푸는 쪽이 둬야 하는 수의 개수 */
    val playerMoveCount: Int get() = (solution.size + 1) / 2

    /** 내 실수 퍼즐: 「더 좋은 수가 있습니다」로 되돌릴 수(UCI) */
    val goodMoves: List<String> get() = candidates.filter { it.grade == CandidateGrade.GOOD }.map { it.move }

    /** 내 실수 퍼즐: 정답 후보(평가 포함). 전술 퍼즐은 null */
    val answer: MistakeCandidate? get() = candidates.firstOrNull { it.grade == CandidateGrade.BEST }
}
