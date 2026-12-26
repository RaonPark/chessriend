package org.raonpark.chessriend.user.port.out

import org.raonpark.chessriend.user.domain.Password

interface PasswordHasher {
    suspend fun hash(password: Password): String

    /** [hash] 가 null 이어도 같은 시간이 걸리게 계산한 뒤 false. 응답 시간으로 가입 여부를 알 수 없게 한다 */
    suspend fun matches(password: Password, hash: String?): Boolean
}
