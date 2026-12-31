package org.raonpark.chessriend.user.adapter.`in`.web

data class ChangeNicknameRequest(val nickname: String)

/** 비밀번호가 로그에 남지 않게 data class 로 만들지 않는다(toString 에 값이 나온다) */
class ChangePasswordRequest(val currentPassword: String, val newPassword: String)
