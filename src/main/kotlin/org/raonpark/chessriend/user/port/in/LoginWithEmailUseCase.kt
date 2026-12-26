package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password

interface LoginWithEmailUseCase {
    /**
     * @throws org.raonpark.chessriend.shared.exception.InvalidCredentialsException 이메일이나 비밀번호가 맞지 않음
     * @throws org.raonpark.chessriend.shared.exception.LoginBlockedException 너무 많이 틀려서 잠시 막음
     */
    suspend fun login(email: EmailAddress, password: Password, network: ClientNetwork): LoginTokens
}
