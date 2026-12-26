package org.raonpark.chessriend.user.adapter.out.persistence

import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.jooq.DSLContext
import org.jooq.conf.ParamType
import org.raonpark.chessriend.jooq.tables.references.PASSWORD_RESETS
import org.raonpark.chessriend.user.port.out.PasswordResetRepository
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Component
class PasswordResetPersistenceAdapter(
    private val databaseClient: DatabaseClient,
    private val dsl: DSLContext,
) : PasswordResetRepository {

    override suspend fun insert(userId: Long, tokenHash: String, expiresAt: Instant) {
        executeUpdate(
            dsl.insertInto(PASSWORD_RESETS)
                .set(PASSWORD_RESETS.TOKEN_HASH, tokenHash)
                .set(PASSWORD_RESETS.USER_ID, userId)
                .set(PASSWORD_RESETS.EXPIRES_AT, expiresAt.toUtc())
                .set(PASSWORD_RESETS.CREATED_AT, OffsetDateTime.now(ZoneOffset.UTC)),
        )
    }

    override suspend fun isUsable(tokenHash: String, now: Instant): Boolean =
        bindQuery(
            dsl.select(PASSWORD_RESETS.USER_ID)
                .from(PASSWORD_RESETS)
                .where(PASSWORD_RESETS.TOKEN_HASH.eq(tokenHash))
                .and(PASSWORD_RESETS.EXPIRES_AT.gt(now.toUtc())),
        )
            .map { _, _ -> true }
            .first()
            .awaitSingleOrNull() ?: false

    override suspend fun consume(tokenHash: String, now: Instant): Long? =
        bindQuery(
            dsl.deleteFrom(PASSWORD_RESETS)
                .where(PASSWORD_RESETS.TOKEN_HASH.eq(tokenHash))
                .and(PASSWORD_RESETS.EXPIRES_AT.gt(now.toUtc()))
                .returning(PASSWORD_RESETS.USER_ID),
        )
            .map { row, _ -> requireNotNull(row.get("user_id", Long::class.java)) }
            .first()
            .awaitSingleOrNull()

    override suspend fun deleteByUser(userId: Long) {
        executeUpdate(dsl.deleteFrom(PASSWORD_RESETS).where(PASSWORD_RESETS.USER_ID.eq(userId)))
    }

    override suspend fun deleteExpired(now: Instant) {
        executeUpdate(dsl.deleteFrom(PASSWORD_RESETS).where(PASSWORD_RESETS.EXPIRES_AT.le(now.toUtc())))
    }

    private fun Instant.toUtc(): OffsetDateTime = atOffset(ZoneOffset.UTC)

    private fun bindQuery(query: org.jooq.Query): DatabaseClient.GenericExecuteSpec {
        var spec = databaseClient.sql(query.getSQL(ParamType.NAMED))
        query.params.values.forEachIndexed { index, param ->
            spec = spec.bind(index, requireNotNull(param.value))
        }
        return spec
    }

    private suspend fun executeUpdate(query: org.jooq.Query): Long =
        bindQuery(query).fetch().rowsUpdated().awaitSingle()
}
