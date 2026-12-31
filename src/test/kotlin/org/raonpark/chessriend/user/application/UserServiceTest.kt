package org.raonpark.chessriend.user.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import org.raonpark.chessriend.shared.exception.UnauthorizedException
import org.raonpark.chessriend.user.domain.User
import org.raonpark.chessriend.user.port.out.UserRepository

class UserServiceTest : DescribeSpec({
    val users = mockk<UserRepository>()
    val service = UserService(users)

    describe("getLoggedInUser") {
        it("사용자를 돌려준다") {
            val alice = User(7L, "alice@example.com", "Alice", hasPassword = true)
            coEvery { users.findById(7L) } returns alice
            service.getLoggedInUser(7L) shouldBe alice
        }

        it("토큰은 유효한데 사용자가 지워졌으면 로그인이 끝난 것으로 본다") {
            coEvery { users.findById(8L) } returns null
            shouldThrow<UnauthorizedException> { service.getLoggedInUser(8L) }
        }
    }
})
