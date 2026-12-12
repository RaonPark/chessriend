package org.raonpark.chessriend.game.adapter.out.persistence

import io.r2dbc.postgresql.codec.Json
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.jooq.DSLContext
import org.jooq.JSONB
import org.jooq.conf.ParamType
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey
import org.raonpark.chessriend.game.port.out.PositionEvalRepository
import org.raonpark.chessriend.jooq.tables.references.POSITION_EVAL_CACHE
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Component
class PositionEvalCachePersistenceAdapter(
    private val databaseClient: DatabaseClient,
    private val dsl: DSLContext,
    private val objectMapper: ObjectMapper,
) : PositionEvalRepository {

    override suspend fun findByKey(key: PositionEvalKey): PositionEval? {
        val query = dsl.select(POSITION_EVAL_CACHE.EVAL_JSON)
            .from(POSITION_EVAL_CACHE)
            .where(
                POSITION_EVAL_CACHE.FEN_KEY.eq(key.fenKey)
                    .and(POSITION_EVAL_CACHE.DEPTH.eq(key.depth))
                    .and(POSITION_EVAL_CACHE.MULTI_PV.eq(key.multiPv)),
            )

        return bindQuery(query)
            .map { row, _ ->
                val json = requireNotNull(row.get("eval_json", Json::class.java)) {
                    "position_eval_cache.eval_json must not be null"
                }
                objectMapper.readValue(json.asString(), PositionEval::class.java)
            }
            .first()
            .awaitSingleOrNull()
    }

    override suspend fun upsert(key: PositionEvalKey, eval: PositionEval) {
        val evalJson = objectMapper.writeValueAsString(eval)
        val now = OffsetDateTime.now(ZoneOffset.UTC)

        val query = dsl.insertInto(POSITION_EVAL_CACHE)
            .set(POSITION_EVAL_CACHE.FEN_KEY, key.fenKey)
            .set(POSITION_EVAL_CACHE.DEPTH, key.depth)
            .set(POSITION_EVAL_CACHE.MULTI_PV, key.multiPv)
            .set(POSITION_EVAL_CACHE.EVAL_JSON, JSONB.jsonb(evalJson))
            .set(POSITION_EVAL_CACHE.CREATED_AT, now)
            .set(POSITION_EVAL_CACHE.LAST_ACCESSED_AT, now)
            .onConflict(
                POSITION_EVAL_CACHE.FEN_KEY,
                POSITION_EVAL_CACHE.DEPTH,
                POSITION_EVAL_CACHE.MULTI_PV,
            )
            .doUpdate()
            .set(POSITION_EVAL_CACHE.EVAL_JSON, JSONB.jsonb(evalJson))
            .set(POSITION_EVAL_CACHE.LAST_ACCESSED_AT, now)

        bindQuery(query)
            .fetch()
            .rowsUpdated()
            .awaitSingle()
    }

    private fun bindQuery(query: org.jooq.Query): DatabaseClient.GenericExecuteSpec {
        var spec = databaseClient.sql(query.getSQL(ParamType.NAMED))
        query.params.entries.forEachIndexed { index, (_, param) ->
            spec = when (val v = param.value) {
                null -> spec.bindNull(index, param.type)
                is JSONB -> spec.bind(index, Json.of(v.data()))
                else -> spec.bind(index, v)
            }
        }
        return spec
    }
}
