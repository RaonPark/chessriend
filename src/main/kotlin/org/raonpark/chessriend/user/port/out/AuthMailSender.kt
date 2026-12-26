package org.raonpark.chessriend.user.port.out

import org.raonpark.chessriend.user.domain.SignupCode
import java.net.URI

/** 보내지 못하면 [org.raonpark.chessriend.shared.exception.MailDeliveryException] 을 던진다 */
interface AuthMailSender {
    suspend fun sendSignupCode(email: String, code: SignupCode)

    suspend fun sendPasswordResetLink(email: String, link: URI)
}
