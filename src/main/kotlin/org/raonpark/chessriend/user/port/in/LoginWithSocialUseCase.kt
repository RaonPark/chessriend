package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.SocialProfile

interface LoginWithSocialUseCase {
    /**
     * 외부 로그인으로 로그인한다. 처음 온 계정이면 같은 이메일의 사용자에 잇고, 없으면 사용자를 만든다.
     *
     * @throws org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
     *   이메일이 확인되지 않았거나, 그 이메일의 사용자에 같은 서비스의 다른 계정이 이미 이어져 있을 때
     */
    suspend fun login(profile: SocialProfile): LoginTokens
}
