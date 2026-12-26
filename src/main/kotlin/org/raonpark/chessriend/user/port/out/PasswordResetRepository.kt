package org.raonpark.chessriend.user.port.out

import java.time.Instant

/** 재설정 링크. 토큰 원문은 받지 않고 해시만 다룬다 */
interface PasswordResetRepository {
    suspend fun insert(userId: Long, tokenHash: String, expiresAt: Instant)

    suspend fun isUsable(tokenHash: String, now: Instant): Boolean

    /** 링크를 써서 없애고 사용자 ID를 준다. 만료됐거나 이미 쓴 링크면 null */
    suspend fun consume(tokenHash: String, now: Instant): Long?

    suspend fun deleteByUser(userId: Long)

    suspend fun deleteExpired(now: Instant)
}
