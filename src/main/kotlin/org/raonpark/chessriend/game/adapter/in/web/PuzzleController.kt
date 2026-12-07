package org.raonpark.chessriend.game.adapter.`in`.web

import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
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
 * 전술 퍼즐 — 내 게임에서 상대 실수로 생긴 전술 기회.
 * 로그인이 없어서 방문자는 브라우저 익명 ID([VISITOR_HEADER])로 나눈다 — 푼 퍼즐은 그 방문자에게 다시 내지 않는다.
 */
@RestController
@RequestMapping("/api/puzzles")
class PuzzleController(
    private val getPuzzleUseCase: GetPuzzleUseCase,
    private val recordPuzzleAttemptUseCase: RecordPuzzleAttemptUseCase,
) {

    /**
     * 무작위 퍼즐 1개 + (테마 기준) 전체·남은 퍼즐 수.
     * - 방문자가 이미 푼 퍼즐은 빼고 고른다. [includeSolved] 면 푼 퍼즐도 낸다("푼 퍼즐 다시 풀기").
     * - [exclude](직전 퍼즐 ID)는 가능하면 피하고, [theme](PuzzleTheme 이름)이 있으면 그 테마 퍼즐만 고른다.
     * - 낼 퍼즐이 없으면 `puzzle: null` (빈 상태 안내용으로 200). 알 수 없는 테마·잘못된 방문자 ID 는 400.
     */
    @GetMapping("/random")
    suspend fun getRandom(
        @RequestParam(required = false) exclude: Long?,
        @RequestParam(required = false) theme: String?,
        @RequestParam(defaultValue = "false") includeSolved: Boolean,
        @RequestHeader(VISITOR_HEADER, required = false) visitorId: String?,
    ): RandomPuzzleResponse {
        val puzzleTheme = theme?.let { parseTheme(it) }
        val visitor = visitorId?.let { VisitorId.parse(it) }
        val filter = PuzzleFilter(
            theme = puzzleTheme,
            excludeId = exclude,
            unsolvedBy = visitor.takeUnless { includeSolved },
        )
        val count = getPuzzleUseCase.count(puzzleTheme, visitor)
        return RandomPuzzleResponse(
            puzzle = getPuzzleUseCase.getRandom(filter)?.let { PuzzleResponse.from(it) },
            totalCount = count.total,
            remainingCount = count.remaining,
        )
    }

    /** 전체 퍼즐 수 + 테마별 퍼즐 수 — 각각 전체와 방문자가 안 푼 수 ("테마 골라 풀기" 칩용) */
    @GetMapping("/themes")
    suspend fun getThemeCounts(
        @RequestHeader(VISITOR_HEADER, required = false) visitorId: String?,
    ): PuzzleThemeCountsResponse {
        val visitor = visitorId?.let { VisitorId.parse(it) }
        return PuzzleThemeCountsResponse.from(
            total = getPuzzleUseCase.count(null, visitor),
            counts = getPuzzleUseCase.countByTheme(visitor),
        )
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

    private fun parseTheme(raw: String): PuzzleTheme =
        PuzzleTheme.entries.find { it.name == raw.trim().uppercase() }
            ?: throw IllegalArgumentException("알 수 없는 퍼즐 테마입니다: $raw")

    companion object {
        /** 브라우저 익명 방문자 ID (UUID) 헤더 */
        const val VISITOR_HEADER = "X-Visitor-Id"
    }
}
