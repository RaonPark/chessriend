package org.raonpark.chessriend.user.port.out

import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.User

interface UserRepository {
    suspend fun findById(id: Long): User?

    suspend fun findByIdentity(provider: AuthProvider, providerUserId: String): User?

    /** 사용자를 만든다. 같은 이메일이 이미 있으면 만들지 않고 null */
    suspend fun insertIfEmailFree(email: String, nickname: String): User?

    suspend fun addIdentity(userId: Long, provider: AuthProvider, providerUserId: String)
}
