package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.PasswordMismatchException
import org.raonpark.chessriend.shared.exception.SocialLoginRejectedException
import org.raonpark.chessriend.user.domain.AuthProvider
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordProof
import org.raonpark.chessriend.user.domain.RefreshToken
import org.raonpark.chessriend.user.domain.SocialLinkResult
import org.raonpark.chessriend.user.domain.SocialProfile
import org.raonpark.chessriend.user.port.`in`.GetUserUseCase
import org.raonpark.chessriend.user.port.`in`.LinkSocialAccountUseCase
import org.raonpark.chessriend.user.port.out.LoginSessionRepository
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

private val log = KotlinLogging.logger {}

@Service
class SocialLinkService(
    private val getUser: GetUserUseCase,
    private val passwordVerifier: PasswordVerifier,
    private val linkWriter: SocialLinkWriter,
) : LinkSocialAccountUseCase {

    override suspend fun confirmPassword(userId: Long, password: Password, network: ClientNetwork): PasswordProof =
        passwordVerifier.verify(getUser.getLoggedInUser(userId).email, password, network) ?: throw PasswordMismatchException()

    override suspend fun link(proof: PasswordProof, loggedIn: RefreshToken?, profile: SocialProfile): SocialLinkResult {
        if (!profile.emailVerified) throw SocialLoginRejectedException("email is not verified")
        return linkWriter.link(proof, loggedIn, profile).also {
            log.info { "Identity link: userId=${proof.userId}, provider=${profile.provider}, result=$it" }
        }
    }

    override suspend fun unlink(userId: Long, provider: AuthProvider, password: Password, network: ClientNetwork): LoginTokens {
        val proof = confirmPassword(userId, password, network)
        val tokens = linkWriter.unlink(proof, provider) ?: throw PasswordMismatchException()
        log.info { "Identity unlinked: userId=$userId, provider=$provider" }
        return tokens
    }
}

/** 연결을 바꾸는 트랜잭션. 비밀번호 계산이 도는 동안 DB 연결을 잡지 않도록 [SocialLinkService] 와 나눴다 */
@Component
class SocialLinkWriter(
    private val userRepository: UserRepository,
    private val loginSessionRepository: LoginSessionRepository,
    private val loginSessionOpener: LoginSessionOpener,
    private val clock: Clock,
) {
    @Transactional
    suspend fun link(proof: PasswordProof, loggedIn: RefreshToken?, profile: SocialProfile): SocialLinkResult {
        // 연결을 시작해 두고 로그아웃한 브라우저에서, 다음 사람이 구글 화면으로 되돌아가 자기 계정을 잇지 못하게 한다
        val userId = loggedIn?.let { loginSessionRepository.findUserId(it.hash(), clock.instant()) }
        if (userId != proof.userId) throw SocialLoginRejectedException("logged out while linking")
        // 옛 비밀번호로 시작해 둔 연결을, 주인이 비밀번호를 바꾼 뒤에 끝내지 못하게 한다
        if (!userRepository.lockIfPasswordIs(proof.userId, proof.passwordHash)) {
            throw SocialLoginRejectedException("password changed while linking")
        }
        if (userRepository.addIdentityIfFree(proof.userId, profile)) return SocialLinkResult.LINKED

        return when (userRepository.findByIdentity(profile.provider, profile.providerUserId)?.id) {
            proof.userId -> SocialLinkResult.LINKED
            null -> throw SocialLoginRejectedException("user already has another account of the same provider")
            else -> SocialLinkResult.USED_BY_OTHER_USER
        }
    }

    /**
     * 연결을 먼저 지우고 로그인 기록을 지운다. 그 계정으로 로그인하는 중이면 끝나기를 기다렸다가 그 기록까지 지워진다.
     *
     * @return 확인하는 동안 비밀번호가 바뀌었으면 null
     */
    @Transactional
    suspend fun unlink(proof: PasswordProof, provider: AuthProvider): LoginTokens? {
        if (!userRepository.lockIfPasswordIs(proof.userId, proof.passwordHash)) return null
        userRepository.removeIdentity(proof.userId, provider)
        loginSessionRepository.deleteByUser(proof.userId)
        return loginSessionOpener.open(proof.userId)
    }
}
