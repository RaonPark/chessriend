package org.raonpark.chessriend.game.adapter.out.persistence

import io.r2dbc.postgresql.codec.Json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.JSONB
import org.jooq.conf.ParamType
import org.jooq.impl.DSL
import tools.jackson.databind.ObjectMapper
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.jooq.tables.references.GAMES
import org.raonpark.chessriend.jooq.tables.references.GAME_ANALYSES
import org.raonpark.chessriend.jooq.tables.references.GAME_FOLDERS
import org.raonpark.chessriend.shared.id.SnowflakeIdGenerator
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import kotlin.time.Duration.Companion.seconds

@Component
class GamePersistenceAdapter(
    private val repository: R2dbcGameRepository,
    private val databaseClient: DatabaseClient,
    private val dsl: DSLContext,
    private val snowflakeIdGenerator: SnowflakeIdGenerator,
    private val objectMapper: ObjectMapper,
) : GameRepository {

    override suspend fun save(game: Game): Game {
        val entity = toEntity(game)
        val saved = repository.save(entity)
        saved.isNewEntity = false
        return toDomain(saved)
    }

    override suspend fun existsBySourceGameId(sourceGameId: String): Boolean =
        repository.existsBySourceGameId(sourceGameId)

    override suspend fun findById(id: Long): Game? =
        repository.findById(id)?.let { toDomain(it) }

    override suspend fun deleteById(id: Long) {
        repository.deleteById(id)
    }

    override suspend fun deleteByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        repository.deleteAllByIdIn(ids)
    }

    override suspend fun deleteAll() {
        repository.deleteAll()
    }

    override suspend fun updateNote(id: Long, note: GameNote) {
        val query = dsl.update(GAMES)
            .set(GAMES.NICKNAME, note.nickname)
            .set(GAMES.MEMO, note.memo)
            .where(GAMES.ID.eq(id))
        executeUpdate(query)
    }

    override suspend fun updateOpening(id: Long, opening: Opening?) {
        val query = dsl.update(GAMES)
            .set(GAMES.OPENING_ECO, opening?.eco)
            .set(GAMES.OPENING_NAME, opening?.name)
            .where(GAMES.ID.eq(id))
        executeUpdate(query)
    }

    override suspend fun findLatestPlayedAt(source: GameSource, ownerUsername: String): java.time.Instant? {
        // max() 대신 ORDER BY … LIMIT 1 — 게임이 없으면 행이 없어 null 로 끝난다 (max 는 null 한 행을 돌려준다)
        val query = dsl.select(GAMES.PLAYED_AT)
            .from(GAMES)
            .where(GAMES.SOURCE.eq(source.name))
            .and(DSL.lower(GAMES.OWNER_USERNAME).eq(ownerUsername.lowercase()))
            .orderBy(GAMES.PLAYED_AT.desc())
            .limit(1)

        return bindQuery(query)
            .map { row, _ -> requireNotNull(row.get("played_at", java.time.Instant::class.java)) }
            .one()
            .awaitSingleOrNull()
    }

    override suspend fun updateAnnotations(id: Long, annotations: GameAnnotation) {
        val json = objectMapper.writeValueAsString(annotations)
        val query = dsl.update(GAMES)
            .set(GAMES.ANNOTATIONS, JSONB.jsonb(json))
            .where(GAMES.ID.eq(id))

        executeUpdate(query)
    }

    override fun findAll(offset: Int, limit: Int, criteria: GameSearchCriteria): Flow<Game> {
        val finalQuery = dsl.select(DSL.asterisk())
            .from(GAMES)
            .where(conditionOf(criteria))
            // 같은 시각 게임끼리도 순서가 고정되도록 id 를 보조 정렬로 — 페이지를 넘겨도 빠지거나 겹치지 않게
            .orderBy(GAMES.PLAYED_AT.desc(), GAMES.ID.desc())
            .limit(limit)
            .offset(offset)

        return bindQuery(finalQuery)
            .map { row, _ ->
                GameEntity(
                    id = requireNotNull(row.get("id", Long::class.java)),
                    source = requireNotNull(row.get("source", String::class.java)),
                    sourceGameId = requireNotNull(row.get("source_game_id", String::class.java)),
                    ownerUsername = requireNotNull(row.get("owner_username", String::class.java)),
                    whiteName = requireNotNull(row.get("white_name", String::class.java)),
                    // 박싱 타입으로 조회 — rating 이 NULL 인 게임(FEN 생성·익명 등)에서 primitive int NPE 방지
                    whiteRating = row.get("white_rating", Int::class.javaObjectType),
                    blackName = requireNotNull(row.get("black_name", String::class.java)),
                    blackRating = row.get("black_rating", Int::class.javaObjectType),
                    result = requireNotNull(row.get("result", String::class.java)),
                    initialTime = requireNotNull(row.get("initial_time", Long::class.java)),
                    increment = requireNotNull(row.get("increment", Long::class.java)),
                    timeCategory = requireNotNull(row.get("time_category", String::class.java)),
                    openingEco = row.get("opening_eco", String::class.java),
                    openingName = row.get("opening_name", String::class.java),
                    moves = requireNotNull(row.get("moves", Json::class.java)),
                    pgn = requireNotNull(row.get("pgn", String::class.java)),
                    playedAt = requireNotNull(row.get("played_at", java.time.Instant::class.java)),
                    importedAt = requireNotNull(row.get("imported_at", java.time.Instant::class.java)),
                    annotations = row.get("annotations", Json::class.java) ?: Json.of("""{"moveComments":{},"variations":[]}"""),
                    nickname = row.get("nickname", String::class.java),
                    memo = row.get("memo", String::class.java),
                ).also { it.isNewEntity = false }
            }.all().asFlow().map { toDomain(it) }
    }

    override suspend fun count(criteria: GameSearchCriteria): Long {
        val query = dsl.selectCount()
            .from(GAMES)
            .where(conditionOf(criteria))

        return bindQuery(query)
            .map { row, _ -> requireNotNull(row.get(0, Long::class.java)) }
            .one()
            .awaitSingle()
    }

    override suspend fun countByOpening(): List<OpeningCount> {
        val gameCount = DSL.count().`as`("game_count")
        val query = dsl.select(GAMES.OPENING_NAME, gameCount)
            .from(GAMES)
            .where(GAMES.OPENING_NAME.isNotNull)
            .groupBy(GAMES.OPENING_NAME)
            .orderBy(gameCount.desc(), GAMES.OPENING_NAME.asc())

        return bindQuery(query)
            .map { row, _ -> OpeningCount(requireNotNull(row.get("opening_name", String::class.java)), requireNotNull(row.get("game_count", Long::class.java))) }
            .all()
            .collectList()
            .awaitSingle()
    }

    override suspend fun countOutcomes(opening: OpeningFilter): OutcomeCounts {
        // 목록의 결과 필터와 같은 조건을 FILTER 절로 — 승 필터를 걸었을 때 나오는 게임 수와 맞는다
        val query = dsl.select(
            DSL.count().filterWhere(outcomeCondition(OwnerOutcome.WIN)).`as`("wins"),
            DSL.count().filterWhere(outcomeCondition(OwnerOutcome.DRAW)).`as`("draws"),
            DSL.count().filterWhere(outcomeCondition(OwnerOutcome.LOSS)).`as`("losses"),
        )
            .from(GAMES)
            .where(openingCondition(opening))

        return bindQuery(query)
            .map { row, _ ->
                OutcomeCounts(
                    wins = requireNotNull(row.get("wins", Long::class.javaObjectType)),
                    draws = requireNotNull(row.get("draws", Long::class.javaObjectType)),
                    losses = requireNotNull(row.get("losses", Long::class.javaObjectType)),
                )
            }
            .one()
            .awaitSingle()
    }

    override suspend fun findAnalyzedOwnerColors(opening: OpeningFilter): Map<Long, Color> {
        val ownerWhite = DSL.field(ownerIsWhite).`as`("owner_white")
        val query = dsl.select(GAMES.ID, ownerWhite)
            .from(GAMES)
            .where(openingCondition(opening))
            .and(hasAnalysis)
            .and(ownerIsWhite.or(ownerIsBlack))

        return bindQuery(query)
            .map { row, _ ->
                val color = if (requireNotNull(row.get("owner_white", Boolean::class.javaObjectType))) Color.WHITE else Color.BLACK
                requireNotNull(row.get("id", Long::class.javaObjectType)) to color
            }
            .all()
            .collectList()
            .awaitSingle()
            .toMap()
    }

    // 소유자가 백/흑인지: 이름과 owner_username을 대소문자 무시 비교 (owner가 빈 문자열이면 둘 다 false)
    private val ownerIsWhite: Condition =
        GAMES.OWNER_USERNAME.ne("").and(DSL.lower(GAMES.WHITE_NAME).eq(DSL.lower(GAMES.OWNER_USERNAME)))
    private val ownerIsBlack: Condition =
        GAMES.OWNER_USERNAME.ne("").and(DSL.lower(GAMES.BLACK_NAME).eq(DSL.lower(GAMES.OWNER_USERNAME)))

    // 엔진 분석을 저장한 게임. EXISTS(SELECT 1 …)는 쓰지 않는다 — selectOne()의 1 이 인라인 파라미터로
    // query.params 에 섞여 bindQuery 의 순번 바인딩이 어긋난다 (openingNameStartsWith 주석과 같은 문제)
    private val hasAnalysis: Condition =
        GAMES.ID.`in`(DSL.select(GAME_ANALYSES.GAME_ID).from(GAME_ANALYSES))

    /** 검색 조건 → WHERE 절. null 비교는 SQL 의미상 `= NULL`이 아닌 isNull()을 사용 */
    private fun conditionOf(criteria: GameSearchCriteria): Condition {
        var condition: Condition = DSL.trueCondition()
        criteria.source?.let { condition = condition.and(GAMES.SOURCE.eq(it.name)) }
        if (criteria.timeCategories.isNotEmpty()) {
            condition = condition.and(GAMES.TIME_CATEGORY.`in`(criteria.timeCategories.map { it.name }))
        }
        criteria.outcome?.let { condition = condition.and(outcomeCondition(it)) }
        criteria.ratingBand?.let { condition = condition.and(opponentRatingCondition(it)) }
        criteria.opening?.let { condition = condition.and(openingCondition(it)) }
        criteria.folderId?.let { folderId ->
            condition = condition.and(
                GAMES.ID.`in`(DSL.select(GAME_FOLDERS.GAME_ID).from(GAME_FOLDERS).where(GAME_FOLDERS.FOLDER_ID.eq(folderId))),
            )
        }
        if (criteria.analyzedOnly) condition = condition.and(hasAnalysis)
        return condition
    }

    /**
     * 이름 "Family: Variation, Sub" 의 앞부분으로 거른다.
     * - 패밀리: "Italian Game" 또는 "Italian Game:…"
     * - 변화: "Italian Game: Two Knights Defense" 또는 "Italian Game: Two Knights Defense,…"
     * - 기본형: 정확히 "Italian Game"
     */
    private fun openingCondition(filter: OpeningFilter): Condition = when (filter) {
        is OpeningFilter.Family -> GAMES.OPENING_NAME.eq(filter.family)
            .or(openingNameStartsWith("${filter.family}:"))
        is OpeningFilter.Variation -> "${filter.family}: ${filter.variation}".let { prefix ->
            GAMES.OPENING_NAME.eq(prefix).or(openingNameStartsWith("$prefix,"))
        }
        is OpeningFilter.Base -> GAMES.OPENING_NAME.eq(filter.family)
    }

    /**
     * LIKE 'prefix%' — prefix 안의 와일드카드(%, _)는 글자 그대로 비교한다.
     * jOOQ `startsWith`·`like(value, escape)` 는 이스케이프용 리터럴을 인라인 파라미터로 만들어 `query.params` 에 섞이고,
     * [bindQuery] 의 순번 바인딩과 개수가 어긋난다. PostgreSQL LIKE 의 기본 이스케이프 문자(백슬래시)로 직접 이스케이프해
     * ESCAPE 절 없이 바인드 값 하나만 쓴다.
     */
    private fun openingNameStartsWith(prefix: String): Condition {
        val escaped = prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return GAMES.OPENING_NAME.like("$escaped%")
    }

    private fun outcomeCondition(outcome: OwnerOutcome): Condition {
        val whiteWin = GAMES.RESULT.eq(GameResult.WHITE_WIN.name)
        val blackWin = GAMES.RESULT.eq(GameResult.BLACK_WIN.name)
        return when (outcome) {
            OwnerOutcome.WIN -> ownerIsWhite.and(whiteWin).or(ownerIsBlack.and(blackWin))
            OwnerOutcome.LOSS -> ownerIsWhite.and(blackWin).or(ownerIsBlack.and(whiteWin))
            OwnerOutcome.DRAW -> GAMES.RESULT.eq(GameResult.DRAW.name)
        }
    }

    private fun opponentRatingCondition(band: RatingBand): Condition {
        // 상대 레이팅 = 소유자 반대편. 소유자가 없으면 상대를 정할 수 없어 레이팅 조건에 걸리지 않음
        val rating: Field<Int?> = DSL.case_()
            .`when`(ownerIsWhite, GAMES.BLACK_RATING)
            .`when`(ownerIsBlack, GAMES.WHITE_RATING)
        val hasOwnerSide = ownerIsWhite.or(ownerIsBlack)
        if (band == RatingBand.UNRATED) return hasOwnerSide.and(rating.isNull)

        var condition = hasOwnerSide.and(rating.isNotNull)
        band.min?.let { condition = condition.and(rating.ge(it)) }
        band.max?.let { condition = condition.and(rating.le(it)) }
        return condition
    }

    private fun bindQuery(query: org.jooq.Query): DatabaseClient.GenericExecuteSpec {
        val sql = query.getSQL(ParamType.NAMED)
        var spec = databaseClient.sql(sql)
        query.params.entries.forEachIndexed { index, (_, param) ->
            spec = when (val v = param.value) {
                // null 값(예: 애칭 지우기)은 타입을 알려 bindNull
                null -> spec.bindNull(index, param.type)
                // R2DBC Postgres 코덱은 jOOQ의 JSONB 타입을 직접 인코딩하지 못함 → R2DBC의 Json 으로 변환
                is JSONB -> spec.bind(index, Json.of(v.data()))
                else -> spec.bind(index, v)
            }
        }
        return spec
    }

    private suspend fun executeUpdate(query: org.jooq.Query) {
        bindQuery(query)
            .fetch()
            .rowsUpdated()
            .awaitSingle()
    }

    private fun toEntity(game: Game): GameEntity {
        val entity = GameEntity(
            id = game.id ?: snowflakeIdGenerator.nextId(),
            source = game.source.name,
            sourceGameId = game.sourceGameId,
            ownerUsername = game.ownerUsername,
            whiteName = game.players.white.name,
            whiteRating = game.players.white.rating,
            blackName = game.players.black.name,
            blackRating = game.players.black.rating,
            result = game.result.name,
            initialTime = game.timeControl.initialTime.inWholeSeconds,
            increment = game.timeControl.increment.inWholeSeconds,
            timeCategory = game.timeControl.category.name,
            openingEco = game.opening?.eco,
            openingName = game.opening?.name,
            moves = Json.of(objectMapper.writeValueAsString(game.moves.map { it.toMap() })),
            pgn = game.pgn,
            playedAt = game.playedAt,
            importedAt = game.importedAt,
            annotations = Json.of(objectMapper.writeValueAsString(game.annotations)),
            nickname = game.note.nickname,
            memo = game.note.memo,
        )
        entity.isNewEntity = game.id == null
        return entity
    }

    private fun toDomain(entity: GameEntity): Game = Game(
        id = entity.id,
        source = GameSource.valueOf(entity.source),
        sourceGameId = entity.sourceGameId,
        ownerUsername = entity.ownerUsername,
        players = Players(
            white = Player(name = entity.whiteName, rating = entity.whiteRating),
            black = Player(name = entity.blackName, rating = entity.blackRating),
        ),
        moves = parseMoves(entity.moves.asString()),
        result = GameResult.valueOf(entity.result),
        timeControl = TimeControl(
            initialTime = entity.initialTime.seconds,
            increment = entity.increment.seconds,
            category = TimeCategory.valueOf(entity.timeCategory),
        ),
        opening = entity.openingName?.let {
            Opening(eco = entity.openingEco, name = it)
        },
        pgn = entity.pgn,
        playedAt = entity.playedAt,
        importedAt = entity.importedAt,
        annotations = parseAnnotations(entity.annotations.asString()),
        note = GameNote(entity.nickname, entity.memo),
    )

    private fun Move.toMap(): Map<String, Any?> = mapOf(
        "number" to number,
        "color" to color.name,
        "san" to san,
        "fen" to fen,
        "timeSpent" to timeSpent?.inWholeSeconds,
        "comment" to comment,
    )

    @Suppress("UNCHECKED_CAST")
    private fun parseMoves(json: String): List<Move> {
        val list = objectMapper.readValue(json, List::class.java) as List<Map<String, Any?>>
        return list.map { map ->
            Move(
                number = (map["number"] as Number).toInt(),
                color = Color.valueOf(map["color"] as String),
                san = map["san"] as String,
                fen = map["fen"] as String,
                timeSpent = (map["timeSpent"] as? Number)?.toLong()?.seconds,
                comment = map["comment"] as? String,
            )
        }
    }

    private fun parseAnnotations(json: String): GameAnnotation =
        objectMapper.readValue(json, GameAnnotation::class.java)
}
