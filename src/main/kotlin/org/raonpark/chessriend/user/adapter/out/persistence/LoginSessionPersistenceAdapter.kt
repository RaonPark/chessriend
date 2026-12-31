package org.raonpark.chessriend.user.adapter.out.persistence

import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.jooq.DSLContext
import org.jooq.conf.ParamType
import org.raonpark.chessriend.jooq.tables.references.LOGIN_SESSIONS
import org.raonpark.chessriend.shared.id.SnowflakeIdGenerator
import org.raonpark.chessriend.user.port.out.LoginSessionRepository
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Component
class LoginSessionPersistenceAdapter(
    private val databaseClient: DatabaseClient,
    private val dsl: DSLContext,
    private val snowflakeIdGenerator: SnowflakeIdGenerator,
) : LoginSessionRepository {

    override suspend fun insert(userId: Long, tokenHash: String, expiresAt: Instant) {
        executeUpdate(
            dsl.insertInto(LOGIN_SESSIONS)
                .set(LOGIN_SESSIONS.ID, snowflakeIdGenerator.nextId())
                .set(LOGIN_SESSIONS.USER_ID, userId)
                .set(LOGIN_SESSIONS.TOKEN_HASH, tokenHash)
                .set(LOGIN_SESSIONS.EXPIRES_AT, expiresAt.toUtc())
                .set(LOGIN_SESSIONS.CREATED_AT, OffsetDateTime.now(ZoneOffset.UTC)),
        )
    }

    override suspend fun extend(tokenHash: String, now: Instant, expiresAt: Instant): Long? =
        bindQuery(
            dsl.update(LOGIN_SESSIONS)
                .set(LOGIN_SESSIONS.EXPIRES_AT, expiresAt.toUtc())
                .where(LOGIN_SESSIONS.TOKEN_HASH.eq(tokenHash))
                .and(LOGIN_SESSIONS.EXPIRES_AT.gt(now.toUtc()))
                .returning(LOGIN_SESSIONS.USER_ID),
        ).awaitUserId()

    override suspend fun findUserId(tokenHash: String, now: Instant): Long? =
        bindQuery(
            dsl.select(LOGIN_SESSIONS.USER_ID).from(LOGIN_SESSIONS)
                .where(LOGIN_SESSIONS.TOKEN_HASH.eq(tokenHash))
                .and(LOGIN_SESSIONS.EXPIRES_AT.gt(now.toUtc())),
        ).awaitUserId()

    override suspend fun deleteByTokenHash(tokenHash: String) {
        executeUpdate(dsl.deleteFrom(LOGIN_SESSIONS).where(LOGIN_SESSIONS.TOKEN_HASH.eq(tokenHash)))
    }

    override suspend fun deleteByUser(userId: Long) {
        executeUpdate(dsl.deleteFrom(LOGIN_SESSIONS).where(LOGIN_SESSIONS.USER_ID.eq(userId)))
    }

    override suspend fun deleteExpired(userId: Long, now: Instant) {
        executeUpdate(
            dsl.deleteFrom(LOGIN_SESSIONS)
                .where(LOGIN_SESSIONS.USER_ID.eq(userId))
                .and(LOGIN_SESSIONS.EXPIRES_AT.le(now.toUtc())),
        )
    }

    private suspend fun DatabaseClient.GenericExecuteSpec.awaitUserId(): Long? =
        map { row, _ -> requireNotNull(row.get("user_id", Long::class.java)) }.first().awaitSingleOrNull()

    private fun Instant.toUtc(): OffsetDateTime = atOffset(ZoneOffset.UTC)

    private fun bindQuery(query: org.jooq.Query): DatabaseClient.GenericExecuteSpec {
        var spec = databaseClient.sql(query.getSQL(ParamType.NAMED))
        query.params.values.forEachIndexed { index, param ->
            spec = spec.bind(index, requireNotNull(param.value))
        }
        return spec
    }

    private suspend fun executeUpdate(query: org.jooq.Query) {
        bindQuery(query).fetch().rowsUpdated().awaitSingle()
    }
}
