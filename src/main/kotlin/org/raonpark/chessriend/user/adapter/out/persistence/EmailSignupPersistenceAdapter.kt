package org.raonpark.chessriend.user.adapter.out.persistence

import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.jooq.DSLContext
import org.jooq.conf.ParamType
import org.raonpark.chessriend.jooq.tables.references.EMAIL_SIGNUPS
import org.raonpark.chessriend.user.domain.EmailSignup
import org.raonpark.chessriend.user.port.out.EmailSignupRepository
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Component
class EmailSignupPersistenceAdapter(
    private val databaseClient: DatabaseClient,
    private val dsl: DSLContext,
) : EmailSignupRepository {

    override suspend fun insert(signup: EmailSignup) {
        executeUpdate(
            dsl.insertInto(EMAIL_SIGNUPS)
                .set(EMAIL_SIGNUPS.TOKEN_HASH, signup.idHash)
                .set(EMAIL_SIGNUPS.EMAIL, signup.email)
                .set(EMAIL_SIGNUPS.PASSWORD_HASH, signup.passwordHash)
                .set(EMAIL_SIGNUPS.CODE_HASH, signup.codeHash)
                .set(EMAIL_SIGNUPS.FAILED_ATTEMPTS, signup.attempts)
                .set(EMAIL_SIGNUPS.CODE_EXPIRES_AT, signup.codeExpiresAt.toUtc())
                .set(EMAIL_SIGNUPS.CREATED_AT, OffsetDateTime.now(ZoneOffset.UTC)),
        )
    }

    override suspend fun findEmail(idHash: String): String? =
        bindQuery(dsl.select(EMAIL_SIGNUPS.EMAIL).from(EMAIL_SIGNUPS).where(EMAIL_SIGNUPS.TOKEN_HASH.eq(idHash)))
            .map { row, _ -> requireNotNull(row.get("email", String::class.java)) }
            .first()
            .awaitSingleOrNull()

    override suspend fun replaceCode(idHash: String, codeHash: String, codeExpiresAt: Instant) {
        executeUpdate(
            dsl.update(EMAIL_SIGNUPS)
                .set(EMAIL_SIGNUPS.CODE_HASH, codeHash)
                .set(EMAIL_SIGNUPS.CODE_EXPIRES_AT, codeExpiresAt.toUtc())
                .set(EMAIL_SIGNUPS.FAILED_ATTEMPTS, 0)
                .where(EMAIL_SIGNUPS.TOKEN_HASH.eq(idHash)),
        )
    }

    override suspend fun takeAttempt(idHash: String, now: Instant, maxAttempts: Int): EmailSignup? =
        bindQuery(
            dsl.update(EMAIL_SIGNUPS)
                .set(EMAIL_SIGNUPS.FAILED_ATTEMPTS, EMAIL_SIGNUPS.FAILED_ATTEMPTS.plus(1))
                .where(EMAIL_SIGNUPS.TOKEN_HASH.eq(idHash))
                .and(EMAIL_SIGNUPS.CODE_EXPIRES_AT.gt(now.toUtc()))
                .and(EMAIL_SIGNUPS.FAILED_ATTEMPTS.lt(maxAttempts))
                .returning(
                    EMAIL_SIGNUPS.EMAIL,
                    EMAIL_SIGNUPS.PASSWORD_HASH,
                    EMAIL_SIGNUPS.CODE_HASH,
                    EMAIL_SIGNUPS.CODE_EXPIRES_AT,
                    EMAIL_SIGNUPS.FAILED_ATTEMPTS,
                ),
        )
            .map { row, _ ->
                EmailSignup(
                    idHash = idHash,
                    email = requireNotNull(row.get("email", String::class.java)),
                    passwordHash = requireNotNull(row.get("password_hash", String::class.java)),
                    codeHash = requireNotNull(row.get("code_hash", String::class.java)),
                    codeExpiresAt = requireNotNull(row.get("code_expires_at", OffsetDateTime::class.java)).toInstant(),
                    attempts = requireNotNull(row.get("failed_attempts", Int::class.javaObjectType)),
                )
            }
            .first()
            .awaitSingleOrNull()

    override suspend fun delete(idHash: String): Boolean =
        executeUpdate(dsl.deleteFrom(EMAIL_SIGNUPS).where(EMAIL_SIGNUPS.TOKEN_HASH.eq(idHash))) == 1L

    override suspend fun deleteCreatedBefore(before: Instant) {
        executeUpdate(dsl.deleteFrom(EMAIL_SIGNUPS).where(EMAIL_SIGNUPS.CREATED_AT.lt(before.toUtc())))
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
