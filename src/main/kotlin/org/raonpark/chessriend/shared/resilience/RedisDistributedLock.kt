package org.raonpark.chessriend.shared.resilience

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactive.awaitFirstOrNull
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.data.redis.core.ReactiveStringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.stereotype.Component
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.toJavaDuration

private val log = KotlinLogging.logger {}

/**
 * 프로덕션/다중 인스턴스용 Reactive Redis 분산 락.
 *
 * - 획득: `SET key token NX PX ttl` (단일 원자 연산)
 * - 해제: Lua 스크립트로 소유 토큰을 비교한 뒤 일치할 때만 `DEL` (타 소유자 락 해제 방지)
 */
@Component
@ConditionalOnProperty(
    name = ["chessriend.infra.store"],
    havingValue = InfraStoreProperties.STORE_REDIS,
)
class RedisDistributedLock(
    private val redisTemplate: ReactiveStringRedisTemplate,
) : DistributedLock {

    private val unlockScript = DefaultRedisScript(UNLOCK_LUA, Long::class.java)

    override suspend fun tryLock(key: String, ttl: Duration): String? {
        require(ttl.inWholeMilliseconds > 0) { "ttl must be positive" }

        val redisKey = "$KEY_PREFIX$key"
        val token = UUID.randomUUID().toString()
        return try {
            val acquired = redisTemplate.opsForValue()
                .setIfAbsent(redisKey, token, ttl.toJavaDuration())
                .awaitSingleOrNull() == true
            if (acquired) token else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis lock acquire failed (fail-open): key=$key" }
            token
        }
    }

    override suspend fun unlock(key: String, token: String) {
        val redisKey = "$KEY_PREFIX$key"
        try {
            redisTemplate.execute(unlockScript, listOf(redisKey), listOf(token)).awaitFirstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn(e) { "Redis lock release failed: key=$key" }
        }
    }

    companion object {
        private const val KEY_PREFIX = "chessriend:lock:"

        private val UNLOCK_LUA = """
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            else
                return 0
            end
        """.trimIndent()
    }
}
