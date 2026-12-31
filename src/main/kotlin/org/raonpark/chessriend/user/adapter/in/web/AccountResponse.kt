package org.raonpark.chessriend.user.adapter.`in`.web

import org.raonpark.chessriend.user.domain.Account

data class ChangeNicknameRequest(val nickname: String)

// 비밀번호가 로그에 남지 않게 요청은 data class 로 만들지 않는다(toString 에 값이 나온다)

class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

class ConfirmPasswordRequest(val password: String)

/** @property authorizationUrl 브라우저가 이동할 구글 주소 */
class GoogleLinkResponse(val authorizationUrl: String)

/** @property google 이어진 구글 계정. 없으면 null */
data class AccountResponse(
    val hasPassword: Boolean,
    val google: GoogleAccountResponse?,
) {
    companion object {
        fun from(account: Account) = AccountResponse(
            hasPassword = account.hasPassword,
            google = account.google?.let { GoogleAccountResponse(it.email) },
        )
    }
}

/** @property email 주소를 저장하기 전에 이은 계정은 다시 구글로 로그인할 때까지 null */
data class GoogleAccountResponse(val email: String?)
