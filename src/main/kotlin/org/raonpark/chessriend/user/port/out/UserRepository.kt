package org.raonpark.chessriend.user.port.out

import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.LoginCredential
import org.raonpark.chessriend.user.domain.User

interface UserRepository {
    suspend fun findById(id: Long): User?

    suspend fun findByIdentity(provider: AuthProvider, providerUserId: String): User?

    suspend fun findCredential(email: String): LoginCredential?

    /** 사용자를 만든다. 같은 이메일이 이미 있으면 만들지 않고 null */
    suspend fun insertIfEmailFree(email: String, nickname: String): User?

    /**
     * 외부 계정을 사용자에 잇는다.
     *
     * @return 그 외부 계정이 이미 이어져 있거나, 사용자에게 같은 [provider] 의 다른 계정이 이어져 있으면 잇지 않고 false
     */
    suspend fun addIdentityIfFree(userId: Long, provider: AuthProvider, providerUserId: String): Boolean

    suspend fun setPassword(userId: Long, passwordHash: String)
}
