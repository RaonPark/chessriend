package org.raonpark.chessriend.user.port.out

import java.time.Instant

/** 로그인 유지 기록. 토큰 원문은 받지 않고 해시만 다룬다 */
interface LoginSessionRepository {
    suspend fun insert(userId: Long, tokenHash: String, expiresAt: Instant)

    /** [now] 에 아직 살아 있는 기록의 만료 시각을 [expiresAt] 으로 늘리고 사용자 ID를 준다. 없으면 null */
    suspend fun extend(tokenHash: String, now: Instant, expiresAt: Instant): Long?

    /** [now] 에 아직 살아 있는 기록의 사용자 ID. 없으면 null */
    suspend fun findUserId(tokenHash: String, now: Instant): Long?

    suspend fun deleteByTokenHash(tokenHash: String)

    /** 그 사용자를 모든 기기에서 로그아웃시킨다 */
    suspend fun deleteByUser(userId: Long)

    suspend fun deleteExpired(userId: Long, now: Instant)
}
