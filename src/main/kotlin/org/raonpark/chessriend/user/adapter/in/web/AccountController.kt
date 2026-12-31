package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.shared.web.clientNetwork
import org.raonpark.chessriend.user.domain.Nickname
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.port.`in`.ManageAccountUseCase
import org.springframework.http.HttpStatus
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.http.server.reactive.ServerHttpResponse
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.security.Principal

/** 계정 페이지 — 닉네임·비밀번호 변경 */
@RestController
@RequestMapping("/api/users/me")
class AccountController(
    private val manageAccount: ManageAccountUseCase,
    private val cookies: AuthCookies,
) {

    @PatchMapping
    suspend fun changeNickname(principal: Principal, @RequestBody body: ChangeNicknameRequest): UserResponse =
        UserResponse.from(manageAccount.changeNickname(principal.userId, Nickname.parse(body.nickname)))

    /** 모든 기기에서 로그아웃되므로 이 브라우저에는 새 로그인 쿠키를 준다 */
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun changePassword(
        principal: Principal,
        @RequestBody body: ChangePasswordRequest,
        request: ServerHttpRequest,
        response: ServerHttpResponse,
    ) {
        val tokens = manageAccount.changePassword(
            userId = principal.userId,
            current = Password(body.currentPassword),
            new = Password.choose(body.newPassword),
            network = request.clientNetwork(),
        )
        cookies.write(response, tokens)
    }

    /** 이름은 액세스 토큰의 사용자 ID다 (`AccessTokenContextRepository`) */
    private val Principal.userId: Long get() = name.toLong()
}
