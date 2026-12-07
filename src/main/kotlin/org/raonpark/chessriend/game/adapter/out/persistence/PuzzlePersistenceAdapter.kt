package org.raonpark.chessriend.game.adapter.out.persistence

import io.r2dbc.spi.Readable
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.conf.ParamType
import org.jooq.impl.DSL
import org.raonpark.chessriend.game.domain.Color
import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.Puzzle
import org.raonpark.chessriend.game.domain.puzzle.PuzzleAttempt
import org.raonpark.chessriend.game.domain.puzzle.PuzzleCount
import org.raonpark.chessriend.game.domain.puzzle.PuzzleFilter
import org.raonpark.chessriend.game.domain.puzzle.PuzzleTheme
import org.raonpark.chessriend.game.port.out.PuzzleAttemptRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.jooq.tables.references.GAME_ANALYSES
import org.raonpark.chessriend.jooq.tables.references.PUZZLES
import org.raonpark.chessriend.jooq.tables.references.PUZZLE_ATTEMPTS
import org.raonpark.chessriend.jooq.tables.references.PUZZLE_GENERATIONS
import org.raonpark.chessriend.shared.id.SnowflakeIdGenerator
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * `puzzles` + `puzzle_generations`(게임별 생성 완료 표시) + `puzzle_attempts`(방문자별 풀이 기록).
 * 정답 수열은 리체스 퍼즐 DB 관례대로 공백 구분 UCI 문자열로, 테마는 `VARCHAR[]`(PuzzleTheme 이름)로 저장한다.
 */
@Component
class PuzzlePersistenceAdapter(
    private val databaseClient: DatabaseClient,
    private val dsl: DSLContext,
    private val snowflakeIdGenerator: SnowflakeIdGenerator,
) : PuzzleRepository, PuzzleAttemptRepository {

    @Transactional
    override suspend fun replaceForGame(gameId: Long, puzzles: List<Puzzle>) {
        // 새 목록에 없는 자리의 퍼즐만 지운다(그 풀이 기록은 CASCADE). 남는 자리는 아래 UPSERT 로 ID 를 유지한다
        val keep = puzzles.map { it.moveIndex }
        val stale = if (keep.isEmpty()) {
            PUZZLES.GAME_ID.eq(gameId)
        } else {
            PUZZLES.GAME_ID.eq(gameId).and(PUZZLES.MOVE_INDEX.notIn(keep))
        }
        executeUpdate(dsl.deleteFrom(PUZZLES).where(stale))

        puzzles.forEach { puzzle ->
            // 재분석으로 바뀔 수 있는 내용 — 같은 자리면 이것만 갱신한다 (id·created_at 유지)
            val content: Map<Field<*>, Any?> = mapOf(
                PUZZLES.COLOR to puzzle.color.name,
                PUZZLES.FEN to puzzle.fen,
                PUZZLES.LAST_MOVE to puzzle.lastMove,
                PUZZLES.LAST_MOVE_SAN to puzzle.lastMoveSan,
                PUZZLES.OPPONENT_CLASSIFICATION to puzzle.opponentClassification,
                PUZZLES.SOLUTION to puzzle.solution.joinToString(" "),
                PUZZLES.PLAYED_SAN to puzzle.playedSan,
                PUZZLES.FOUND_IN_GAME to puzzle.foundInGame,
                PUZZLES.THEMES to puzzle.themes.sortedBy { it.ordinal }.map { it.name }.toTypedArray<String?>(),
            )
            executeUpdate(
                dsl.insertInto(PUZZLES)
                    .set(PUZZLES.ID, snowflakeIdGenerator.nextId())
                    .set(PUZZLES.GAME_ID, gameId)
                    .set(PUZZLES.MOVE_INDEX, puzzle.moveIndex)
                    .set(PUZZLES.CREATED_AT, puzzle.createdAt.atOffset(ZoneOffset.UTC))
                    .set(content)
                    .onConflict(PUZZLES.GAME_ID, PUZZLES.MOVE_INDEX)
                    .doUpdate()
                    .set(content),
            )
        }

        val now = OffsetDateTime.now(ZoneOffset.UTC)
        executeUpdate(
            dsl.insertInto(PUZZLE_GENERATIONS)
                .set(PUZZLE_GENERATIONS.GAME_ID, gameId)
                .set(PUZZLE_GENERATIONS.PUZZLE_COUNT, puzzles.size)
                .set(PUZZLE_GENERATIONS.GENERATED_AT, now)
                .onConflict(PUZZLE_GENERATIONS.GAME_ID)
                .doUpdate()
                .set(PUZZLE_GENERATIONS.PUZZLE_COUNT, puzzles.size)
                .set(PUZZLE_GENERATIONS.GENERATED_AT, now),
        )
    }

    override suspend fun findRandom(filter: PuzzleFilter): Puzzle? {
        val conditions = buildList {
            filter.excludeId?.let { add(PUZZLES.ID.ne(it)) }
            filter.theme?.let { add(hasTheme(it)) }
            filter.unsolvedBy?.let { add(notAttemptedBy(it)) }
        }
        // 퍼즐 수가 개인 게임 규모(수천 개 이하)라 ORDER BY random() 으로 충분
        val query = dsl.select(DSL.asterisk())
            .from(PUZZLES)
            .where(conditions)
            .orderBy(DSL.rand())
            .limit(1)

        return bindQuery(query)
            .map { row, _ -> toDomain(row) }
            .first()
            .awaitSingleOrNull()
    }

    override suspend fun existsById(id: Long): Boolean =
        bindQuery(dsl.selectOne().from(PUZZLES).where(PUZZLES.ID.eq(id)))
            .map { _, _ -> true }
            .first()
            .awaitSingleOrNull() ?: false

    override suspend fun count(theme: PuzzleTheme?, visitorId: VisitorId?): PuzzleCount {
        val query = dsl.select(DSL.count(), remainingCount(visitorId))
            .from(PUZZLES)
            .where(theme?.let { hasTheme(it) } ?: DSL.noCondition())
        return bindQuery(query)
            .map { row, _ -> toCount(row, 0) }
            .one()
            .awaitSingle()
    }

    override suspend fun countByTheme(visitorId: VisitorId?): Map<PuzzleTheme, PuzzleCount> {
        // FROM puzzles, unnest(puzzles.themes) AS t(theme) GROUP BY theme
        val unnested = DSL.unnest(PUZZLES.THEMES).`as`("t", "theme")
        val themeField = unnested.field("theme", String::class.java)
            ?: error("unnest alias column missing")
        val query = dsl.select(themeField, DSL.count(), remainingCount(visitorId))
            .from(PUZZLES, unnested)
            .groupBy(themeField)

        return bindQuery(query)
            .map { row, _ -> requireNotNull(row.get(0, String::class.java)) to toCount(row, 1) }
            .all()
            .collectList()
            .awaitSingle()
            .mapNotNull { (name, count) -> themeOf(name)?.let { it to count } }
            .toMap()
    }

    override suspend fun recordFirst(attempt: PuzzleAttempt): Boolean {
        // 퍼즐이 있을 때만 넣고(FK 위반 방지 — 그 사이 지워졌으면 무시), 이미 기록이 있으면 첫 기록을 유지
        val query = dsl.insertInto(
            PUZZLE_ATTEMPTS,
            PUZZLE_ATTEMPTS.VISITOR_ID,
            PUZZLE_ATTEMPTS.PUZZLE_ID,
            PUZZLE_ATTEMPTS.OUTCOME,
            PUZZLE_ATTEMPTS.HINT_USED,
            PUZZLE_ATTEMPTS.ATTEMPTED_AT,
        )
            .select(
                dsl.select(
                    DSL.`val`(attempt.visitorId.value, PUZZLE_ATTEMPTS.VISITOR_ID),
                    PUZZLES.ID,
                    DSL.`val`(attempt.outcome.name, PUZZLE_ATTEMPTS.OUTCOME),
                    DSL.`val`(attempt.hintUsed, PUZZLE_ATTEMPTS.HINT_USED),
                    DSL.`val`(attempt.attemptedAt.atOffset(ZoneOffset.UTC), PUZZLE_ATTEMPTS.ATTEMPTED_AT),
                )
                    .from(PUZZLES)
                    .where(PUZZLES.ID.eq(attempt.puzzleId)),
            )
            .onConflictDoNothing()
        return executeUpdate(query) > 0
    }

    /** 그 방문자의 풀이 기록이 없는 퍼즐 */
    private fun notAttemptedBy(visitorId: VisitorId): Condition =
        DSL.notExists(
            dsl.selectOne()
                .from(PUZZLE_ATTEMPTS)
                .where(PUZZLE_ATTEMPTS.PUZZLE_ID.eq(PUZZLES.ID))
                .and(PUZZLE_ATTEMPTS.VISITOR_ID.eq(visitorId.value)),
        )

    /** 방문자가 안 푼 퍼즐 수 (`count(*) FILTER (WHERE NOT EXISTS ...)`). 방문자를 모르면 전체 수 */
    private fun remainingCount(visitorId: VisitorId?): Field<Int> =
        visitorId?.let { DSL.count().filterWhere(notAttemptedBy(it)) } ?: DSL.count()

    private fun toCount(row: Readable, from: Int) = PuzzleCount(
        total = requireNotNull(row.get(from, Long::class.java)),
        remaining = requireNotNull(row.get(from + 1, Long::class.java)),
    )

    /** `:theme = ANY(themes)` */
    private fun hasTheme(theme: PuzzleTheme) = DSL.`val`(theme.name).eq(DSL.any(PUZZLES.THEMES))

    /** 테마 이름이 바뀌거나 빠져도 기존 행 조회가 깨지지 않도록 모르는 이름은 버린다 */
    private fun themeOf(name: String): PuzzleTheme? = PuzzleTheme.entries.find { it.name == name }

    override suspend fun findGameIdsPendingGeneration(): List<Long> {
        val query = dsl.select(GAME_ANALYSES.GAME_ID)
            .from(GAME_ANALYSES)
            .leftJoin(PUZZLE_GENERATIONS).on(PUZZLE_GENERATIONS.GAME_ID.eq(GAME_ANALYSES.GAME_ID))
            .where(PUZZLE_GENERATIONS.GAME_ID.isNull)
            .orderBy(GAME_ANALYSES.ANALYZED_AT.desc())

        return bindQuery(query)
            .map { row, _ -> requireNotNull(row.get("game_id", Long::class.java)) }
            .all()
            .collectList()
            .awaitSingle()
    }

    private fun toDomain(row: Readable): Puzzle = Puzzle(
        id = requireNotNull(row.get("id", Long::class.java)),
        gameId = requireNotNull(row.get("game_id", Long::class.java)),
        moveIndex = requireNotNull(row.get("move_index", Int::class.java)),
        color = Color.valueOf(requireNotNull(row.get("color", String::class.java))),
        fen = requireNotNull(row.get("fen", String::class.java)),
        lastMove = requireNotNull(row.get("last_move", String::class.java)),
        lastMoveSan = requireNotNull(row.get("last_move_san", String::class.java)),
        opponentClassification = requireNotNull(row.get("opponent_classification", String::class.java)),
        solution = requireNotNull(row.get("solution", String::class.java)).split(" ").filter { it.isNotBlank() },
        playedSan = requireNotNull(row.get("played_san", String::class.java)),
        foundInGame = requireNotNull(row.get("found_in_game", Boolean::class.javaObjectType)),
        themes = row.get("themes", Array<String>::class.java).orEmpty().mapNotNull { themeOf(it) }.toSet(),
        createdAt = requireNotNull(row.get("created_at", OffsetDateTime::class.java)).toInstant(),
    )

    private fun bindQuery(query: org.jooq.Query): DatabaseClient.GenericExecuteSpec {
        val sql = query.getSQL(ParamType.NAMED)
        var spec = databaseClient.sql(sql)
        // 인라인 값(selectOne() 의 1 등)은 SQL 에 그대로 들어가므로 바인딩하지 않는다
        query.params.values.filterNot { it.isInline }.forEachIndexed { index, param ->
            spec = when (val v = param.value) {
                null -> spec.bindNull(index, param.type)
                else -> spec.bind(index, v)
            }
        }
        return spec
    }

    private suspend fun executeUpdate(query: org.jooq.Query): Long =
        bindQuery(query)
            .fetch()
            .rowsUpdated()
            .awaitSingle()
}
