package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.user.application.AuthMailLimiter
import org.raonpark.chessriend.user.domain.SignupId

// 비밀번호·코드·토큰이 로그에 남지 않게 요청은 data class 로 만들지 않는다(toString 에 값이 나온다)

class EmailPasswordRequest(val email: String, val password: String)

class ResendSignupCodeRequest(val signupId: String)

class VerifySignupRequest(val signupId: String, val code: String)

class PasswordResetRequest(val email: String)

class ConfirmPasswordResetRequest(val token: String, val password: String)

/** @property resendAfterSeconds 코드를 다시 받을 수 있을 때까지 */
class SignupResponse(val signupId: String, val resendAfterSeconds: Long) {
    companion object {
        fun from(signupId: SignupId) = SignupResponse(signupId.value, AuthMailLimiter.RESEND_AFTER.inWholeSeconds)
    }
}

data class ResendSignupCodeResponse(
    val resendAfterSeconds: Long = AuthMailLimiter.RESEND_AFTER.inWholeSeconds,
)
