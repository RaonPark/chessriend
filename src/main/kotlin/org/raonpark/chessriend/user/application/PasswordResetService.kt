package org.raonpark.chessriend.user.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.PasswordResetUnavailableException
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.PasswordResetToken
import org.raonpark.chessriend.user.port.`in`.ResetPasswordUseCase
import org.raonpark.chessriend.user.port.out.AuthMailSender
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.raonpark.chessriend.user.port.out.PasswordResetRepository
import org.raonpark.chessriend.user.port.out.UserRepository
import org.springframework.beans.factory.DisposableBean
import org.springframework.stereotype.Service
import java.time.Clock

private val log = KotlinLogging.logger {}

@Service
class PasswordResetService(
    private val userRepository: UserRepository,
    private val passwordResetRepository: PasswordResetRepository,
    private val passwordHasher: PasswordHasher,
    private val mailSender: AuthMailSender,
    private val mailLimiter: AuthMailLimiter,
    private val accountWriter: EmailAccountWriter,
    private val properties: AuthProperties,
    private val clock: Clock,
) : ResetPasswordUseCase, DisposableBean {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("password-reset-mail"))

    override suspend fun request(email: EmailAddress, network: ClientNetwork) {
        mailLimiter.acquire(email.value, network)
        mailLimiter.sent(email.value)
        // 사용자 조회부터 응답과 따로 돌린다 — 걸린 시간이나 발송 실패로 가입 여부가 드러나지 않게
        scope.launch { sendLink(email.value) }
    }

    private suspend fun sendLink(email: String) {
        try {
            // 비밀번호가 없는 계정은 구글로 가입한 것이라 비밀번호를 만들지 않는다
            val userId = userRepository.findCredential(email)?.takeIf { it.passwordHash != null }?.userId ?: return
            val now = clock.instant()
            val token = PasswordResetToken.generate()
            passwordResetRepository.deleteExpired(now)
            passwordResetRepository.insert(userId, token.hash(), now + PasswordResetToken.TTL)
            mailSender.sendPasswordResetLink(email, properties.webUrl("$RESET_PATH${token.value}"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error(e) { "Password reset mail failed" }
        }
    }

    override suspend fun confirm(token: PasswordResetToken, password: Password) {
        // 쓸 수 없는 링크로 비밀번호 계산을 시키지 못하게 먼저 확인한다. 실제로 쓰는 것은 아래 트랜잭션이다
        if (!passwordResetRepository.isUsable(token.hash(), clock.instant())) throw PasswordResetUnavailableException()
        accountWriter.resetPassword(token.hash(), passwordHasher.hash(password))
    }

    override fun destroy() = scope.cancel()

    companion object {
        /** 프론트 `/reset-password` 라우트와 짝. `#` 뒤는 서버로 가지 않아 접속 로그에 토큰이 남지 않는다 */
        const val RESET_PATH = "/reset-password#token="
    }
}
