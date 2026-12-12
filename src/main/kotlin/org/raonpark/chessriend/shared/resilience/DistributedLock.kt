package org.raonpark.chessriend.shared.resilience

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.time.Duration

/**
 * 키 기반 분산/로컬 락 추상화.
 *
 * 획득 시 고유 토큰을 돌려주고, 해제 시 그 토큰을 검증해 다른 소유자의 락을 실수로 풀지 않도록 한다.
 */
interface DistributedLock {
    /** 락 획득에 성공하면 소유 토큰을, 이미 잠겨 있으면 `null`을 돌려준다. */
    suspend fun tryLock(key: String, ttl: Duration): String?

    /** 내가 획득한 [token] 과 일치할 때만 락을 해제한다. */
    suspend fun unlock(key: String, token: String)
}

/**
 * 락을 획득한 경우에만 [block] 을 실행하고, 종료(정상/예외/취소) 시 반드시 해제한다.
 * 이미 잠겨 있으면 [block] 을 실행하지 않고 `null`을 돌려준다.
 */
suspend inline fun <T> DistributedLock.withLockOrNull(
    key: String,
    ttl: Duration,
    block: () -> T,
): T? {
    val token = tryLock(key, ttl) ?: return null
    return try {
        block()
    } finally {
        withContext(NonCancellable) {
            unlock(key, token)
        }
    }
}
