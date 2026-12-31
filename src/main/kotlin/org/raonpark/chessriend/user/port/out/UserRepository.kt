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
     * @return 그 외부 계정이 이미 이어져 있거나, 사용자에게 같은 서비스의 다른 계정이 이어져 있으면 잇지 않고 false
     */
    suspend fun addIdentityIfFree(userId: Long, provider: AuthProvider, providerUserId: String): Boolean

    suspend fun setNickname(userId: Long, nickname: String)

    suspend fun setPassword(userId: Long, passwordHash: String)

    /** 저장된 비밀번호가 아직 [currentHash] 일 때만 [newHash] 로 바꾼다. 바꾸지 않았으면 false */
    suspend fun replacePassword(userId: Long, currentHash: String, newHash: String): Boolean

    /**
     * 저장된 비밀번호가 아직 [passwordHash] 인지 보고, 그렇다면 트랜잭션이 끝날 때까지 바뀌지 않게 잡아 둔다.
     * 다른 트랜잭션이 바꾸는 중이면 끝나기를 기다렸다가 바뀐 값으로 판단한다.
     */
    suspend fun lockIfPasswordIs(userId: Long, passwordHash: String): Boolean
}
