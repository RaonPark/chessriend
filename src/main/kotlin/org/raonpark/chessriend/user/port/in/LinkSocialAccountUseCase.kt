package org.raonpark.chessriend.user.port.`in`

import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordProof
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.SocialLinkResult
import org.raonpark.chessriend.user.domain.SocialProfile

/** 로그인한 사용자가 외부 계정을 잇고 끊는다. 이메일이 서로 달라도 된다 */
interface LinkSocialAccountUseCase {

    /**
     * 외부 로그인에 다녀오기 전에 비밀번호를 확인한다. 받은 증표를 [link] 에 넘긴다.
     *
     * @throws org.raonpark.chessriend.shared.exception.PasswordMismatchException 맞지 않음
     * @throws org.raonpark.chessriend.shared.exception.LoginBlockedException 너무 많이 틀려서 잠시 막음
     */
    suspend fun confirmPassword(userId: Long, password: Password, network: ClientNetwork): PasswordProof

    /**
     * @param loggedIn 돌아온 브라우저의 로그인. 없으면 null
     * @throws org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
     *   그 외부 계정의 이메일이 확인되지 않았거나, 다녀오는 동안 로그아웃했거나 비밀번호가 바뀌었거나,
     *   같은 서비스의 다른 계정이 이미 이어져 있을 때
     */
    suspend fun link(proof: PasswordProof, loggedIn: RefreshToken?, profile: SocialProfile): SocialLinkResult

    /**
     * 연결을 끊고 모든 기기에서 로그아웃시킨다. 비밀번호가 없는 계정은 로그인할 방법이 없어지므로 끊을 수 없다.
     *
     * @return 지금 브라우저가 계속 쓸 새 로그인
     * @throws org.raonpark.chessriend.shared.exception.PasswordMismatchException 비밀번호가 맞지 않거나 없음
     * @throws org.raonpark.chessriend.shared.exception.LoginBlockedException 너무 많이 틀려서 잠시 막음
     */
    suspend fun unlink(userId: Long, provider: AuthProvider, password: Password, network: ClientNetwork): LoginTokens
}
