package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordResetToken

interface ResetPasswordUseCase {
    /**
     * 재설정 링크를 메일로 보낸다. 가입 여부를 알 수 없게, 보낼 계정이 없거나(가입되지 않은 이메일, 구글로 가입한 계정) 발송에 실패해도 조용히 끝난다.
     *
     * @throws org.raonpark.chessriend.shared.exception.MailRequestLimitException 메일을 너무 자주 요청함
     */
    suspend fun request(email: EmailAddress, network: ClientNetwork)

    /**
     * 비밀번호를 바꾸고 그 사용자의 로그인을 모두 끊는다.
     *
     * @throws org.raonpark.chessriend.shared.exception.PasswordResetUnavailableException 만료됐거나 이미 쓴 링크
     */
    suspend fun confirm(token: PasswordResetToken, password: Password)
}
