package org.raonpark.chessriend.game.adapter.`in`.web

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.analysis.GamePhase
import org.raonpark.chessriend.game.domain.puzzle.MistakePuzzleRules
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleMode
import org.raonpark.chessriend.game.domain.puzzle.PuzzleScope
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.port.`in`.GetPuzzleUseCase
import org.raonpark.chessriend.game.port.`in`.RecordPuzzleAttemptUseCase
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

/**
 * 내 게임에서 만든 퍼즐 — 전술 퍼즐(상대 실수로 생긴 전술 기회)과 내 실수 퍼즐(내가 실수한 장면에서 최선수 찾기).
 * 로그인이 없어서 방문자는 브라우저 익명 ID([VISITOR_HEADER])로 나눈다 — 푼 퍼즐은 그 방문자에게 다시 내지 않는다.
 */
@RestController
@RequestMapping("/api/puzzles")
class PuzzleController(
    private val getPuzzleUseCase: GetPuzzleUseCase,
    private val recordPuzzleAttemptUseCase: RecordPuzzleAttemptUseCase,
) {

    /**
     * 무작위 퍼즐 1개 + (고른 종류·필터 기준) 전체·남은 퍼즐 수.
     * - [mode]: `TACTIC`(기본) | `MISTAKE`. 전술은 [theme](PuzzleTheme 이름), 내 실수는 [classification](`mistake` | `blunder`)·
     *   [phase](`OPENING` | `MIDDLEGAME` | `ENDGAME`)로 좁힌다.
     * - 방문자가 이미 푼 퍼즐은 빼고 고른다. [includeSolved] 면 푼 퍼즐도 낸다("푼 퍼즐 다시 풀기").
     * - [exclude](직전 퍼즐 ID)는 가능하면 피한다.
     * - 낼 퍼즐이 없으면 `puzzle: null` (빈 상태 안내용으로 200). 알 수 없는 값, 종류에 맞지 않는 필터, 잘못된 방문자 ID 는 400.
     */
    @GetMapping("/random")
    suspend fun getRandom(
        @RequestParam(required = false) exclude: Long?,
        @RequestParam(required = false) mode: String?,
        @RequestParam(required = false) theme: String?,
        @RequestParam(required = false) classification: String?,
        @RequestParam(required = false) phase: String?,
        @RequestParam(defaultValue = "false") includeSolved: Boolean,
        @RequestHeader(VISITOR_HEADER, required = false) visitorId: String?,
    ): RandomPuzzleResponse {
        val scope = parseScope(mode, theme, classification, phase)
        val visitor = visitorId?.let { VisitorId.parse(it) }
        val filter = PuzzleFilter(
            scope = scope,
            excludeId = exclude,
            unsolvedBy = visitor.takeUnless { includeSolved },
        )
        val count = getPuzzleUseCase.count(scope, visitor)
        return RandomPuzzleResponse(
            puzzle = getPuzzleUseCase.getRandom(filter)?.let { PuzzleResponse.from(it) },
            totalCount = count.total,
            remainingCount = count.remaining,
        )
    }

    /** 전술 퍼즐 수 + 테마별 수 — 각각 전체와 방문자가 안 푼 수 (전술 탭 왼쪽 메뉴용) */
    @GetMapping("/themes")
    suspend fun getThemeCounts(
        @RequestHeader(VISITOR_HEADER, required = false) visitorId: String?,
    ): PuzzleThemeCountsResponse {
        val visitor = visitorId?.let { VisitorId.parse(it) }
        return PuzzleThemeCountsResponse.from(
            total = getPuzzleUseCase.count(PuzzleScope(mode = PuzzleMode.TACTIC), visitor),
            counts = getPuzzleUseCase.countByTheme(visitor),
        )
    }

    /** 내 실수 퍼즐 수 — 전체, 내 수 분류별, 장면 단계별. 각각 전체와 방문자가 안 푼 수 (내 실수 탭 왼쪽 메뉴용) */
    @GetMapping("/mistake-counts")
    suspend fun getMistakeCounts(
        @RequestHeader(VISITOR_HEADER, required = false) visitorId: String?,
    ): MistakePuzzleCountsResponse {
        val visitor = visitorId?.let { VisitorId.parse(it) }
        return MistakePuzzleCountsResponse.from(getPuzzleUseCase.countMistakes(visitor))
    }

    /** 퍼즐 결과 기록 — 첫 기록만 남는다. 방문자 ID 가 없거나 잘못되면 400, 퍼즐이 없으면 404 */
    @PostMapping("/{id}/attempts")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun recordAttempt(
        @PathVariable id: Long,
        @RequestHeader(VISITOR_HEADER, required = false) visitorId: String?,
        @RequestBody request: PuzzleAttemptRequest,
    ) {
        val visitor = VisitorId.parse(requireNotNull(visitorId) { "$VISITOR_HEADER 헤더가 필요합니다" })
        recordPuzzleAttemptUseCase.record(request.toDomain(id, visitor, Instant.now()))
    }

    /** 종류와 그 종류의 필터. 종류에 맞지 않는 필터는 400 */
    private fun parseScope(mode: String?, theme: String?, classification: String?, phase: String?): PuzzleScope {
        val puzzleMode = mode?.let { parseMode(it) } ?: PuzzleMode.TACTIC
        when (puzzleMode) {
            PuzzleMode.TACTIC -> require(classification == null && phase == null) {
                "classification·phase 는 내 실수 퍼즐(mode=MISTAKE)에만 쓸 수 있습니다"
            }
            PuzzleMode.MISTAKE -> require(theme == null) { "theme 은 전술 퍼즐(mode=TACTIC)에만 쓸 수 있습니다" }
        }
        return PuzzleScope(
            mode = puzzleMode,
            theme = theme?.let { parseTheme(it) },
            classification = classification?.let { parseClassification(it) },
            phase = phase?.let { parsePhase(it) },
        )
    }

    private fun parseMode(raw: String): PuzzleMode =
        PuzzleMode.entries.find { it.name == raw.trim().uppercase() }
            ?: throw IllegalArgumentException("알 수 없는 퍼즐 종류입니다: $raw")

    private fun parseTheme(raw: String): PuzzleTheme =
        PuzzleTheme.entries.find { it.name == raw.trim().uppercase() }
            ?: throw IllegalArgumentException("알 수 없는 퍼즐 테마입니다: $raw")

    private fun parseClassification(raw: String): String =
        raw.trim().lowercase().takeIf { MistakePuzzleRules.isTarget(it) }
            ?: throw IllegalArgumentException("알 수 없는 실수 분류입니다: $raw")

    private fun parsePhase(raw: String): GamePhase =
        GamePhase.entries.find { it.name == raw.trim().uppercase() }
            ?: throw IllegalArgumentException("알 수 없는 장면 단계입니다: $raw")

    companion object {
        /** 브라우저 익명 방문자 ID (UUID) 헤더 */
        const val VISITOR_HEADER = "X-Visitor-Id"
    }
}
