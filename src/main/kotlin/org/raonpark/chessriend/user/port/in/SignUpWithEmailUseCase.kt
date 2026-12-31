package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.SignupCode
import org.raonpark.chessriend.user.domain.SignupId

interface SignUpWithEmailUseCase {
    /**
     * 가입을 시작하고 코드를 메일로 보낸다. 이미 가입된 이메일이어도 똑같이 동작한다.
     *
     * @throws org.raonpark.chessriend.shared.exception.MailRequestLimitException 메일을 너무 자주 요청함
     * @throws org.raonpark.chessriend.shared.exception.MailDeliveryException 메일을 보내지 못함
     */
    suspend fun start(email: EmailAddress, password: Password, network: ClientNetwork): SignupId

    /**
     * 새 코드를 보낸다. 전에 보낸 코드는 못 쓰게 되고 틀린 횟수도 0부터 센다.
     *
     * @throws org.raonpark.chessriend.shared.exception.SignupUnavailableException 그런 가입이 없음
     */
    suspend fun resendCode(signupId: SignupId, network: ClientNetwork)

    /**
     * 코드를 확인하고 가입을 끝낸 뒤 로그인한다. 가입된 이메일인지는 코드로 주인임을 확인한 뒤에만 알려 준다.
     *
     * @throws org.raonpark.chessriend.shared.exception.EmailAlreadyRegisteredException 이미 가입된 이메일. 있던 계정은 바뀌지 않는다
     * @throws org.raonpark.chessriend.shared.exception.SignupCodeMismatchException 코드가 틀림
     * @throws org.raonpark.chessriend.shared.exception.SignupUnavailableException 만료됐거나, 너무 많이 틀렸거나, 이미 끝난 가입
     * @throws org.raonpark.chessriend.shared.exception.SignupCodeLimitException 새 코드를 받아 가며 하루 동안 너무 많이 틀림
     */
    suspend fun verify(signupId: SignupId, code: SignupCode, network: ClientNetwork): LoginTokens
}
