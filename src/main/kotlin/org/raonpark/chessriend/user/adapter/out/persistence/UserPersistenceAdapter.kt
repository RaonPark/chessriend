package org.raonpark.chessriend.user.adapter.out.persistence

import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.jooq.DSLContext
import org.jooq.conf.ParamType
import org.raonpark.chessriend.jooq.tables.references.USERS
import org.raonpark.chessriend.jooq.tables.references.USER_IDENTITIES
import org.raonpark.chessriend.shared.id.SnowflakeIdGenerator
import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.LoginCredential
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.stereotype.Component
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Component
class UserPersistenceAdapter(
    private val databaseClient: DatabaseClient,
    private val dsl: DSLContext,
    private val snowflakeIdGenerator: SnowflakeIdGenerator,
) : UserRepository {

    private val userColumns = listOf(USERS.ID, USERS.EMAIL, USERS.NICKNAME, USERS.PASSWORD_HASH.isNotNull.`as`("has_password"))

    override suspend fun findById(id: Long): User? =
        findOne(dsl.select(userColumns).from(USERS).where(USERS.ID.eq(id)))

    override suspend fun findByIdentity(provider: AuthProvider, providerUserId: String): User? =
        findOne(
            dsl.select(userColumns)
                .from(USER_IDENTITIES)
                .join(USERS).on(USERS.ID.eq(USER_IDENTITIES.USER_ID))
                .where(USER_IDENTITIES.PROVIDER.eq(provider.name))
                .and(USER_IDENTITIES.PROVIDER_USER_ID.eq(providerUserId)),
        )

    override suspend fun findCredential(email: String): LoginCredential? =
        bindQuery(dsl.select(USERS.ID, USERS.PASSWORD_HASH).from(USERS).where(USERS.EMAIL.eq(email)))
            .map { row, _ ->
                LoginCredential(
                    userId = requireNotNull(row.get("id", Long::class.java)),
                    passwordHash = row.get("password_hash", String::class.java),
                )
            }
            .first()
            .awaitSingleOrNull()

    override suspend fun insertIfEmailFree(email: String, nickname: String): User? {
        val id = snowflakeIdGenerator.nextId()
        val now = OffsetDateTime.now(ZoneOffset.UTC)
        val inserted = executeUpdate(
            dsl.insertInto(USERS)
                .set(USERS.ID, id)
                .set(USERS.EMAIL, email)
                .set(USERS.NICKNAME, nickname)
                .set(USERS.CREATED_AT, now)
                .set(USERS.UPDATED_AT, now)
                .onConflict(USERS.EMAIL).doNothing(),
        )
        return if (inserted == 1L) User(id, email, nickname, hasPassword = false) else null
    }

    override suspend fun addIdentityIfFree(userId: Long, provider: AuthProvider, providerUserId: String): Boolean =
        executeUpdate(
            dsl.insertInto(USER_IDENTITIES)
                .set(USER_IDENTITIES.PROVIDER, provider.name)
                .set(USER_IDENTITIES.PROVIDER_USER_ID, providerUserId)
                .set(USER_IDENTITIES.USER_ID, userId)
                .set(USER_IDENTITIES.CREATED_AT, OffsetDateTime.now(ZoneOffset.UTC))
                // 기본 키(외부 계정)와 유니크(사용자마다 서비스 하나) 둘 다 본다
                .onConflictDoNothing(),
        ) == 1L

    override suspend fun setNickname(userId: Long, nickname: String) {
        executeUpdate(
            dsl.update(USERS)
                .set(USERS.NICKNAME, nickname)
                .set(USERS.UPDATED_AT, OffsetDateTime.now(ZoneOffset.UTC))
                .where(USERS.ID.eq(userId)),
        )
    }

    override suspend fun setPassword(userId: Long, passwordHash: String) {
        executeUpdate(
            dsl.update(USERS)
                .set(USERS.PASSWORD_HASH, passwordHash)
                .set(USERS.UPDATED_AT, OffsetDateTime.now(ZoneOffset.UTC))
                .where(USERS.ID.eq(userId)),
        )
    }

    override suspend fun replacePassword(userId: Long, currentHash: String, newHash: String): Boolean =
        executeUpdate(
            dsl.update(USERS)
                .set(USERS.PASSWORD_HASH, newHash)
                .set(USERS.UPDATED_AT, OffsetDateTime.now(ZoneOffset.UTC))
                .where(USERS.ID.eq(userId)).and(USERS.PASSWORD_HASH.eq(currentHash)),
        ) == 1L

    override suspend fun lockIfPasswordIs(userId: Long, passwordHash: String): Boolean =
        bindQuery(
            dsl.select(USERS.ID).from(USERS)
                .where(USERS.ID.eq(userId)).and(USERS.PASSWORD_HASH.eq(passwordHash))
                .forShare(),
        ).map { _, _ -> true }.first().awaitSingleOrNull() ?: false

    private suspend fun findOne(query: org.jooq.Query): User? =
        bindQuery(query)
            .map { row, _ ->
                User(
                    id = requireNotNull(row.get("id", Long::class.java)),
                    email = requireNotNull(row.get("email", String::class.java)),
                    nickname = requireNotNull(row.get("nickname", String::class.java)),
                    hasPassword = row.get("has_password", Boolean::class.javaObjectType) == true,
                )
            }
            .first()
            .awaitSingleOrNull()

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
