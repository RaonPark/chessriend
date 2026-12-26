package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.shared.web.clientNetwork
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordResetToken
import org.raonpark.chessriend.user.domain.SignupCode
import org.raonpark.chessriend.user.domain.SignupId
import org.raonpark.chessriend.user.port.`in`.LoginWithEmailUseCase
import org.raonpark.chessriend.user.port.`in`.ResetPasswordUseCase
import org.raonpark.chessriend.user.port.`in`.SignUpWithEmailUseCase
import org.springframework.http.HttpStatus
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.http.server.reactive.ServerHttpResponse
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

/** 이메일 가입·로그인·비밀번호 재설정. 로그인하지 않아도 열리지만 CSRF 토큰은 필요하다 */
@RestController
@RequestMapping("/api/auth")
class EmailAuthController(
    private val signUp: SignUpWithEmailUseCase,
    private val loginWithEmail: LoginWithEmailUseCase,
    private val resetPassword: ResetPasswordUseCase,
    private val cookies: AuthCookies,
) {

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    suspend fun startSignup(@RequestBody body: EmailPasswordRequest, request: ServerHttpRequest): SignupResponse =
        SignupResponse.from(
            signUp.start(EmailAddress.parse(body.email), Password.choose(body.password), request.clientNetwork()),
        )

    @PostMapping("/signup/resend")
    suspend fun resendSignupCode(
        @RequestBody body: ResendSignupCodeRequest,
        request: ServerHttpRequest,
    ): ResendSignupCodeResponse {
        signUp.resendCode(SignupId(body.signupId), request.clientNetwork())
        return ResendSignupCodeResponse()
    }

    @PostMapping("/signup/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun verifySignup(
        @RequestBody body: VerifySignupRequest,
        request: ServerHttpRequest,
        response: ServerHttpResponse,
    ) {
        cookies.write(response, signUp.verify(SignupId(body.signupId), SignupCode(body.code), request.clientNetwork()))
    }

    @PostMapping("/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun login(@RequestBody body: EmailPasswordRequest, request: ServerHttpRequest, response: ServerHttpResponse) {
        val tokens = loginWithEmail.login(EmailAddress.parse(body.email), Password(body.password), request.clientNetwork())
        cookies.write(response, tokens)
    }

    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun requestPasswordReset(@RequestBody body: PasswordResetRequest, request: ServerHttpRequest) {
        resetPassword.request(EmailAddress.parse(body.email), request.clientNetwork())
    }

    /** 모든 기기에서 로그아웃되므로 이 브라우저의 쿠키도 지운다 */
    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun confirmPasswordReset(@RequestBody body: ConfirmPasswordResetRequest, response: ServerHttpResponse) {
        resetPassword.confirm(PasswordResetToken(body.token), Password.choose(body.password))
        cookies.clear(response)
    }
}
