package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.user.port.`in`.GetUserUseCase
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.security.Principal

@RestController
@RequestMapping("/api/users")
class UserController(
    private val getUser: GetUserUseCase,
) {

    /** [principal] 의 이름은 액세스 토큰의 사용자 ID다 (`AccessTokenContextRepository`) */
    @GetMapping("/me")
    suspend fun getMe(principal: Principal): UserResponse =
        UserResponse.from(getUser.getLoggedInUser(principal.name.toLong()))
}
