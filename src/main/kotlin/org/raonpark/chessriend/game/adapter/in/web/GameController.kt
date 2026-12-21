package org.raonpark.chessriend.game.adapter.`in`.web

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.GameSource
import org.raonpark.chessriend.game.domain.TimeCategory
import org.raonpark.chessriend.game.domain.GameSearchCriteria
import org.raonpark.chessriend.game.domain.OpeningFilter
import org.raonpark.chessriend.game.domain.OwnerOutcome
import org.raonpark.chessriend.game.domain.RatingBand
import org.raonpark.chessriend.game.port.`in`.CreateGameFromPgnUseCase
import org.raonpark.chessriend.game.port.`in`.GetGameAnalysisUseCase
import org.raonpark.chessriend.game.port.`in`.GetGameUseCase
import org.raonpark.chessriend.game.port.`in`.GetOpeningSummaryUseCase
import org.raonpark.chessriend.game.port.`in`.ImportGameUseCase
import org.raonpark.chessriend.game.port.`in`.ManageFolderUseCase
import org.raonpark.chessriend.game.port.out.GameFetchCriteria
import org.springframework.http.MediaType
import org.springframework.http.codec.ServerSentEvent
import org.springframework.web.bind.annotation.*
import java.time.Instant

@RestController
@RequestMapping("/api/games")
class GameController(
    private val importGameUseCase: ImportGameUseCase,
    private val createGameFromPgnUseCase: CreateGameFromPgnUseCase,
    private val getGameUseCase: GetGameUseCase,
    private val getGameAnalysisUseCase: GetGameAnalysisUseCase,
    private val manageFolderUseCase: ManageFolderUseCase,
    private val getOpeningSummaryUseCase: GetOpeningSummaryUseCase,
) {

    @GetMapping
    suspend fun getGames(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
        @RequestParam(required = false) source: GameSource?,
        // 여러 개를 받는다: ?timeCategory=BULLET&timeCategory=ULTRABULLET (하나만 보내던 호출도 그대로)
        @RequestParam(required = false) timeCategory: List<TimeCategory>?,
        @RequestParam(required = false) outcome: OwnerOutcome?,
        @RequestParam(required = false) ratingBand: RatingBand?,
        // 오프닝: 패밀리 전체 / 패밀리+변화 / 패밀리+기본형(변화 이름 없음)
        @RequestParam(required = false) openingFamily: String?,
        @RequestParam(required = false) openingVariation: String?,
        @RequestParam(defaultValue = "false") openingBase: Boolean,
        @RequestParam(required = false) folderId: Long?,
        @RequestParam(defaultValue = "false") analyzed: Boolean,
    ): PagedGameResponse {
        val criteria = GameSearchCriteria(
            source = source,
            timeCategories = timeCategory.orEmpty().toSet(),
            outcome = outcome,
            ratingBand = ratingBand,
            opening = OpeningFilter.of(openingFamily, openingVariation, openingBase),
            folderId = folderId,
            analyzedOnly = analyzed,
        )
        val result = getGameUseCase.getGames(page, size, criteria)
        // 페이지의 게임들 분석 요약을 한 번에 조회 (N+1 방지)
        val gameIds = result.content.mapNotNull { it.id }
        val summaries = getGameAnalysisUseCase.findSummaries(gameIds)
        val folders = manageFolderUseCase.findFoldersOfGames(gameIds)
        return PagedGameResponse(
            content = result.content.map {
                GameResponse.from(it, getGameUseCase.finalFenOf(it), summaries[it.id], folders[it.id].orEmpty())
            },
            page = result.page,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
            hasNext = result.hasNext,
            hasPrevious = result.hasPrevious,
        )
    }

    /** LNB "오프닝별" 묶음: 오프닝 이름별 게임 수 (많은 순) */
    @GetMapping("/openings")
    suspend fun getOpeningGroups(): List<OpeningFamilyResponse> =
        getGameUseCase.getOpeningGroups().map { OpeningFamilyResponse.from(it) }

    /**
     * 오프닝 머리판: 대표 장면·수순, 소유자 관점 전적, 내 쪽 cp loss 평균. 목록 필터와 상관없이 그 오프닝 전체로 센다.
     * 고르는 규칙은 목록과 같다 — 패밀리는 꼭 있어야 하고, 변화와 기본형은 함께 고를 수 없다(어기면 400).
     */
    @GetMapping("/openings/summary")
    suspend fun getOpeningSummary(
        @RequestParam(required = false) openingFamily: String?,
        @RequestParam(required = false) openingVariation: String?,
        @RequestParam(defaultValue = "false") openingBase: Boolean,
    ): OpeningSummaryResponse {
        val filter = requireNotNull(OpeningFilter.of(openingFamily, openingVariation, openingBase)) {
            "오프닝(openingFamily)을 골라야 합니다."
        }
        return OpeningSummaryResponse.from(getOpeningSummaryUseCase.getOpeningSummary(filter))
    }

    @GetMapping("/{id}")
    suspend fun getGame(@PathVariable id: Long): GameDetailResponse {
        val game = getGameUseCase.getGame(id)
        val analysis = getGameAnalysisUseCase.findAnalysis(id)
        return GameDetailResponse.from(game, analysis)
    }

    /** 게임 애칭·메모 저장 (빈 값은 지움). 정리된 값을 돌려줌 */
    @PutMapping("/{id}/note")
    suspend fun updateNote(@PathVariable id: Long, @RequestBody request: GameNoteRequest): GameNoteResponse =
        GameNoteResponse.from(getGameUseCase.updateNote(id, request.nickname, request.memo))

    @PutMapping("/{id}/annotations")
    suspend fun updateAnnotations(
        @PathVariable id: Long,
        @RequestBody request: AnnotationRequest,
    ) {
        getGameUseCase.updateAnnotations(id, request.toDomain())
    }

    @DeleteMapping("/{id}")
    suspend fun deleteGame(@PathVariable id: Long) {
        getGameUseCase.deleteGame(id)
    }

    @DeleteMapping("/batch")
    suspend fun deleteGames(@RequestBody ids: List<Long>) {
        getGameUseCase.deleteGames(ids)
    }

    @DeleteMapping("/all")
    suspend fun deleteAllGames() {
        getGameUseCase.deleteAllGames()
    }

    @PostMapping("/from-pgn")
    suspend fun createGameFromPgn(@RequestBody request: CreateGameFromPgnRequest): GameResponse {
        val game = createGameFromPgnUseCase.createFromPgn(request.toCommand())
        return GameResponse.from(game, getGameUseCase.finalFenOf(game))
    }

    /**
     * 가져오기 상태. 가져오기는 EventSource(SSE)라 429 쿨다운을 화면이 읽지 못하므로, 누르기 전에 이걸로 확인한다.
     */
    @GetMapping("/import/status")
    suspend fun getImportStatus(
        @RequestParam source: GameSource,
        @RequestParam username: String,
    ): ImportStatusResponse =
        ImportStatusResponse.from(importGameUseCase.getImportStatus(source, username))

    @GetMapping("/import", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun importGames(
        @RequestParam source: GameSource,
        @RequestParam username: String,
        @RequestParam(required = false) since: Instant?,
        @RequestParam(required = false) until: Instant?,
        @RequestParam(required = false) max: Int?,
        @RequestParam(required = false) timeCategory: TimeCategory?,
        @RequestParam(required = false) rated: Boolean?,
        @RequestParam(required = false) color: Color?,
        @RequestParam(required = false) vs: String?,
    ): Flow<ServerSentEvent<Any>> {
        val criteria = GameFetchCriteria(
            username = username,
            since = since,
            until = until,
            max = max,
            timeCategory = timeCategory,
            rated = rated,
            color = color,
            vs = vs,
        )

        return importGameUseCase.importGames(source, criteria)
            .map { game -> GameResponse.from(game, getGameUseCase.finalFenOf(game)) }
            .map { game ->
                ServerSentEvent.builder<Any>()
                    .data(game)
                    .build()
            }
            .onCompletion { cause ->
                if (cause == null) {
                    emit(
                        ServerSentEvent.builder<Any>()
                            .event("complete")
                            .data("done")
                            .build()
                    )
                }
            }
    }
}
