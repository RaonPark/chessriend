package org.raonpark.chessriend.game.adapter.`in`.web

import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.domain.analysis.GameAnalysisSummary
import org.raonpark.chessriend.game.domain.analysis.SideAnalysisSummary
import org.raonpark.chessriend.game.port.`in`.CreateGameFromPgnCommand
import java.time.Instant
import org.raonpark.chessriend.game.domain.analysis.AnalysisAvailability
import org.raonpark.chessriend.game.domain.analysis.AnalysisBlockReason

data class GameResponse(
    val id: String,
    val source: String,
    val sourceGameId: String,
    val ownerUsername: String,
    val white: PlayerResponse,
    val black: PlayerResponse,
    val result: String,
    val timeControl: TimeControlResponse,
    val opening: OpeningResponse?,
    val totalMoves: Int,
    /** 마지막 수를 둔 뒤의 장면 (목록 썸네일). 수가 없으면 시작 장면 */
    val finalFen: String,
    val playedAt: Instant,
    /** 분석 완료된 게임만 값이 있음 (목록에서 "분석됨" 표시용) */
    val analysisSummary: AnalysisSummaryResponse? = null,
    /** 이 게임이 들어 있는 폴더들 (목록의 폴더 태그) */
    val folders: List<FolderTagResponse> = emptyList(),
    val nickname: String? = null,
    val memo: String? = null,
) {
    companion object {
        fun from(
            game: Game,
            finalFen: String,
            analysisSummary: GameAnalysisSummary? = null,
            folders: List<Folder> = emptyList(),
        ): GameResponse = GameResponse(
            id = requireNotNull(game.id) { "Game id required" }.toString(),
            source = game.source.name,
            sourceGameId = game.sourceGameId,
            ownerUsername = game.ownerUsername,
            white = PlayerResponse(game.players.white.name, game.players.white.rating),
            black = PlayerResponse(game.players.black.name, game.players.black.rating),
            result = game.result.toPgnResult(),
            timeControl = TimeControlResponse(
                time = game.timeControl.toString(),
                category = game.timeControl.category.name,
            ),
            opening = game.opening?.let { OpeningResponse(it.eco, it.name) },
            totalMoves = game.totalMoves,
            finalFen = finalFen,
            playedAt = game.playedAt,
            analysisSummary = analysisSummary?.let { AnalysisSummaryResponse.from(it) },
            folders = folders.map { FolderTagResponse(requireNotNull(it.id) { "Folder id required" }.toString(), it.name) },
            nickname = game.note.nickname,
            memo = game.note.memo,
        )
    }
}

data class FolderTagResponse(val id: String, val name: String)

data class GameNoteRequest(val nickname: String? = null, val memo: String? = null)

data class GameNoteResponse(val nickname: String?, val memo: String?) {
    companion object {
        fun from(note: GameNote): GameNoteResponse = GameNoteResponse(note.nickname, note.memo)
    }
}

data class AnalysisSummaryResponse(
    val depth: Int,
    val white: SideAnalysisSummaryResponse,
    val black: SideAnalysisSummaryResponse,
) {
    companion object {
        fun from(summary: GameAnalysisSummary): AnalysisSummaryResponse = AnalysisSummaryResponse(
            depth = summary.depth,
            white = SideAnalysisSummaryResponse.from(summary.white),
            black = SideAnalysisSummaryResponse.from(summary.black),
        )
    }
}

data class SideAnalysisSummaryResponse(
    val brilliant: Int,
    val blunder: Int,
    val mistake: Int,
    val inaccuracy: Int,
    val acpl: Int?,
) {
    companion object {
        fun from(side: SideAnalysisSummary): SideAnalysisSummaryResponse = SideAnalysisSummaryResponse(
            brilliant = side.brilliant,
            blunder = side.blunder,
            mistake = side.mistake,
            inaccuracy = side.inaccuracy,
            acpl = side.acpl,
        )
    }
}

/** LNB "오프닝별" 한 패밀리. [variations] 의 variation=null 은 변화 이름 없는 게임(기본형) */
data class OpeningFamilyResponse(
    val family: String,
    val count: Long,
    val variations: List<OpeningVariationResponse>,
) {
    companion object {
        fun from(group: OpeningFamilyCount) = OpeningFamilyResponse(
            family = group.family,
            count = group.count,
            variations = group.variations.map { OpeningVariationResponse(it.variation, it.count) },
        )
    }
}

data class OpeningVariationResponse(val variation: String?, val count: Long)

/**
 * 오프닝 머리판. 목록 필터와 상관없이 그 오프닝 전체로 센다.
 * [variation]은 변화를 골랐을 때만, [line]은 오프닝 표에 그 이름이 있을 때만, [avgAcpl]은 [analyzedCount]가 1 이상일 때만 값이 있다.
 */
data class OpeningSummaryResponse(
    val family: String,
    val variation: String?,
    val line: OpeningLineResponse?,
    val wins: Long,
    val draws: Long,
    val losses: Long,
    val analyzedCount: Int,
    val avgAcpl: Int?,
) {
    companion object {
        fun from(summary: OpeningSummary) = OpeningSummaryResponse(
            family = summary.filter.family,
            variation = (summary.filter as? OpeningFilter.Variation)?.variation,
            line = summary.line?.let { OpeningLineResponse(fen = it.fen, moves = it.moves) },
            wins = summary.record.wins,
            draws = summary.record.draws,
            losses = summary.record.losses,
            analyzedCount = summary.analyzedCount,
            avgAcpl = summary.avgAcpl,
        )
    }
}

/** 오프닝 표의 대표 라인 — [moves]를 둔 뒤의 장면이 [fen] */
data class OpeningLineResponse(val fen: String, val moves: List<String>)

data class PlayerResponse(
    val name: String,
    val rating: Int?,
)

data class TimeControlResponse(
    val time: String,
    val category: String,
)

data class OpeningResponse(
    val eco: String?,
    val name: String,
)

data class MoveResponse(
    val number: Int,
    val color: String,
    val san: String,
    /** 이 수 직후 남은 시계 (ms). PGN에 %clk가 없으면 null */
    val clockMs: Long? = null,
    /** 이 수에 쓴 시간 (ms) */
    val timeSpentMs: Long? = null,
) {
    companion object {
        fun from(move: Move, clock: MoveClock? = null): MoveResponse = MoveResponse(
            number = move.number,
            color = move.color.name,
            san = move.san,
            clockMs = clock?.remaining?.inWholeMilliseconds,
            timeSpentMs = clock?.spent?.inWholeMilliseconds,
        )
    }
}

data class GameDetailResponse(
    val id: String,
    val source: String,
    val sourceGameId: String,
    val ownerUsername: String,
    val white: PlayerResponse,
    val black: PlayerResponse,
    val result: String,
    val timeControl: TimeControlResponse,
    val opening: OpeningResponse?,
    val moves: List<MoveResponse>,
    val annotations: AnnotationResponse,
    val totalMoves: Int,
    val playedAt: Instant,
    val nickname: String? = null,
    val memo: String? = null,
    /** 대국 시작 시계 (ms). 수별 시계가 있는 게임만 값이 있음 — 아직 수를 두지 않은 쪽의 시계 표시용 */
    val initialClockMs: Long? = null,
) {
    companion object {
        fun from(game: Game, analysis: GameAnalysisData? = null): GameDetailResponse {
            val clocks = game.moveClocks()
            val hasClocks = clocks.any { it != null }
            return GameDetailResponse(
            id = requireNotNull(game.id) { "Game id required" }.toString(),
            source = game.source.name,
            sourceGameId = game.sourceGameId,
            ownerUsername = game.ownerUsername,
            white = PlayerResponse(game.players.white.name, game.players.white.rating),
            black = PlayerResponse(game.players.black.name, game.players.black.rating),
            result = game.result.toPgnResult(),
            timeControl = TimeControlResponse(
                time = game.timeControl.toString(),
                category = game.timeControl.category.name,
            ),
            opening = game.opening?.let { OpeningResponse(it.eco, it.name) },
            moves = game.moves.mapIndexed { i, move -> MoveResponse.from(move, clocks[i]) },
            annotations = AnnotationResponse.from(game.annotations, analysis),
            totalMoves = game.totalMoves,
            playedAt = game.playedAt,
            nickname = game.note.nickname,
            memo = game.note.memo,
            initialClockMs = game.timeControl.initialTime.inWholeMilliseconds.takeIf { hasClocks && it > 0 },
            )
        }
    }
}

/** PGN 문자열로 게임을 생성하는 요청. */
data class CreateGameFromPgnRequest(
    val pgn: String,
    val ownerUsername: String = "",
) {
    fun toCommand(): CreateGameFromPgnCommand = CreateGameFromPgnCommand(
        pgn = pgn,
        ownerUsername = ownerUsername,
    )
}

data class AnnotationRequest(
    val moveComments: Map<String, String> = emptyMap(),
    val variations: List<VariationRequest> = emptyList(),
    // 한 릴리즈 동안 프론트가 보내던 페이로드 호환을 위해 필드는 유지하되 silently drop
    val analysis: GameAnalysisRequest? = null,
    val moveArrows: Map<String, List<BoardArrowDto>> = emptyMap(),
    val interestingMoves: List<Int> = emptyList(),
) {
    fun toDomain(): GameAnnotation = GameAnnotation(
        moveComments = moveComments,
        variations = variations.map { it.toDomain() },
        moveArrows = moveArrows.toDomainArrows(),
        interestingMoves = interestingMoves.distinct().sorted(),
    )
}

data class BoardArrowDto(
    val startSquare: String,
    val endSquare: String,
    val color: String,
) {
    fun toDomain(): BoardArrow = BoardArrow(startSquare = startSquare, endSquare = endSquare, color = color)

    companion object {
        fun from(arrow: BoardArrow): BoardArrowDto =
            BoardArrowDto(startSquare = arrow.startSquare, endSquare = arrow.endSquare, color = arrow.color)
    }
}

// 빈 목록은 "화살표 없음"과 같으므로 키 자체를 저장하지 않는다
private fun Map<String, List<BoardArrowDto>>.toDomainArrows(): Map<String, List<BoardArrow>> =
    filterValues { it.isNotEmpty() }.mapValues { (_, arrows) -> arrows.map { it.toDomain() } }

private fun Map<String, List<BoardArrow>>.toArrowDtos(): Map<String, List<BoardArrowDto>> =
    mapValues { (_, arrows) -> arrows.map { BoardArrowDto.from(it) } }

data class GameAnalysisRequest(
    val evaluations: List<MoveEvaluationRequest>,
    val depth: Int,
    val analyzedAt: String,
) {
    fun toDomain(): GameAnalysisData = GameAnalysisData(
        evaluations = evaluations.map { it.toDomain() },
        depth = depth,
        analyzedAt = analyzedAt,
    )
}

data class MoveEvaluationRequest(
    val moveIndex: Int,
    val evalBefore: EvalScoreDto,
    val evalAfter: EvalScoreDto,
    val cpLoss: Int,
    val classification: String?,
) {
    fun toDomain(): MoveEvaluationData = MoveEvaluationData(
        moveIndex = moveIndex,
        evalBefore = evalBefore.toDomain(),
        evalAfter = evalAfter.toDomain(),
        cpLoss = cpLoss,
        classification = classification,
    )
}

data class EvalScoreDto(
    val cp: Int? = null,
    val mate: Int? = null,
) {
    fun toDomain(): EvalScore = EvalScore(cp = cp, mate = mate)

    companion object {
        fun from(score: EvalScore): EvalScoreDto = EvalScoreDto(cp = score.cp, mate = score.mate)
    }
}

data class VariationRequest(
    val startMoveIndex: Int,
    val moves: List<String>,
    val comment: String = "",
    val moveComments: Map<String, String> = emptyMap(),
    val moveArrows: Map<String, List<BoardArrowDto>> = emptyMap(),
    val interestingMoves: List<Int> = emptyList(),
) {
    fun toDomain(): org.raonpark.chessriend.game.domain.Variation =
        org.raonpark.chessriend.game.domain.Variation(
            startMoveIndex = startMoveIndex,
            moves = moves,
            comment = comment,
            moveComments = moveComments,
            moveArrows = moveArrows.toDomainArrows(),
            interestingMoves = interestingMoves.distinct().sorted(),
        )
}

data class AnnotationResponse(
    val moveComments: Map<String, String>,
    val variations: List<VariationResponse>,
    val analysis: GameAnalysisResponse? = null,
    val moveArrows: Map<String, List<BoardArrowDto>> = emptyMap(),
    val interestingMoves: List<Int> = emptyList(),
) {
    companion object {
        fun from(annotation: GameAnnotation, analysis: GameAnalysisData? = null): AnnotationResponse =
            AnnotationResponse(
                moveComments = annotation.moveComments,
                variations = annotation.variations.map { VariationResponse.from(it) },
                analysis = analysis?.let { GameAnalysisResponse.from(it) },
                moveArrows = annotation.moveArrows.toArrowDtos(),
                interestingMoves = annotation.interestingMoves,
            )
    }
}

data class GameAnalysisResponse(
    val evaluations: List<MoveEvaluationResponse>,
    val depth: Int,
    val analyzedAt: String,
) {
    companion object {
        fun from(data: GameAnalysisData): GameAnalysisResponse = GameAnalysisResponse(
            evaluations = data.evaluations.map { MoveEvaluationResponse.from(it) },
            depth = data.depth,
            analyzedAt = data.analyzedAt,
        )
    }
}

data class MoveEvaluationResponse(
    val moveIndex: Int,
    val evalBefore: EvalScoreDto,
    val evalAfter: EvalScoreDto,
    val cpLoss: Int,
    val classification: String?,
) {
    companion object {
        fun from(data: MoveEvaluationData): MoveEvaluationResponse = MoveEvaluationResponse(
            moveIndex = data.moveIndex,
            evalBefore = EvalScoreDto.from(data.evalBefore),
            evalAfter = EvalScoreDto.from(data.evalAfter),
            cpLoss = data.cpLoss,
            classification = data.classification,
        )
    }
}

data class VariationResponse(
    val startMoveIndex: Int,
    val moves: List<String>,
    val comment: String,
    val moveComments: Map<String, String> = emptyMap(),
    val moveArrows: Map<String, List<BoardArrowDto>> = emptyMap(),
    val interestingMoves: List<Int> = emptyList(),
) {
    companion object {
        fun from(v: org.raonpark.chessriend.game.domain.Variation): VariationResponse =
            VariationResponse(
                startMoveIndex = v.startMoveIndex,
                moves = v.moves,
                comment = v.comment,
                moveComments = v.moveComments,
                moveArrows = v.moveArrows.toArrowDtos(),
                interestingMoves = v.interestingMoves,
            )
    }
}

/** 백엔드 분석 SSE 진행률 이벤트 페이로드. */
data class AnalysisProgressEvent(
    val current: Int,
    val total: Int,
)

data class PagedGameResponse(
    val content: List<GameResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
    val hasNext: Boolean,
    val hasPrevious: Boolean,
)

/** 게임 분석을 지금 시작할 수 있는지 — 막혔으면 화면이 버튼을 끄고 [blockedBy] 에 맞는 문구를 보여 준다 */
data class AnalysisRunStatusResponse(
    val blockedBy: AnalysisBlockReason?,
) {
    companion object {
        fun from(availability: AnalysisAvailability) = AnalysisRunStatusResponse(blockedBy = availability.blockedBy)
    }
}

/** 가져오기 상태 — 화면이 가져오기 버튼을 켤지, 어느 시각 이후를 가져올지 알린다 */
data class ImportStatusResponse(
    val latestGameAt: Instant?,
    val cooldownRemainingSeconds: Long,
) {
    companion object {
        fun from(status: ImportStatus) = ImportStatusResponse(
            latestGameAt = status.latestGameAt,
            cooldownRemainingSeconds = status.cooldownRemainingSeconds,
        )
    }
}
