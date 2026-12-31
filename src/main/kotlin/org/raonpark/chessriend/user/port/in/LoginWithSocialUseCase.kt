package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.SocialProfile

interface LoginWithSocialUseCase {
    /**
     * 외부 로그인으로 로그인한다. 처음 온 계정이면 같은 이메일의 사용자에 잇고, 없으면 사용자를 만든다.
     *
     * @throws org.raonpark.chessriend.shared.exception.EmailAlreadyRegisteredException
     *   그 이메일의 사용자가 있지만 이을 수 없을 때. 이메일과 비밀번호로 로그인해야 한다
     * @throws org.raonpark.chessriend.shared.exception.SocialLoginRejectedException 이메일이 확인되지 않았을 때
     */
    suspend fun login(profile: SocialProfile): LoginTokens
}
