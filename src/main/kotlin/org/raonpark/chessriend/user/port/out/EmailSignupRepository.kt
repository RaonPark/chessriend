package org.raonpark.chessriend.user.port.out

import org.raonpark.chessriend.user.domain.EmailSignup
import java.time.Instant

interface EmailSignupRepository {
    suspend fun insert(signup: EmailSignup)

    suspend fun findEmail(idHash: String): String?

    /** 새 코드로 바꾸고 확인 횟수를 0으로 되돌린다 */
    suspend fun replaceCode(idHash: String, codeHash: String, codeExpiresAt: Instant)

    /**
     * 확인 횟수를 하나 쓰고 가입을 읽는다. 코드가 만료됐거나 [maxAttempts] 번을 다 썼거나 없는 가입이면 null.
     * 비교하기 전에 먼저 세므로, 한꺼번에 여러 코드를 보내도 횟수를 넘길 수 없다.
     */
    suspend fun takeAttempt(idHash: String, now: Instant, maxAttempts: Int): EmailSignup?

    /** @return 지웠으면 true, 이미 없으면 false */
    suspend fun delete(idHash: String): Boolean

    suspend fun deleteCreatedBefore(before: Instant)
}
