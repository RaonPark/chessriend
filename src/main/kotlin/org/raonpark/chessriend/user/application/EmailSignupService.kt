package org.raonpark.chessriend.user.application

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.shared.exception.EmailAlreadyRegisteredException
import org.raonpark.chessriend.shared.exception.SignupCodeMismatchException
import org.raonpark.chessriend.shared.exception.SignupUnavailableException
import org.raonpark.chessriend.user.domain.EmailAddress
import org.raonpark.chessriend.user.domain.EmailSignup
import org.raonpark.chessriend.user.domain.LoginTokens
import org.raonpark.chessriend.user.domain.Password
import org.raonpark.chessriend.user.domain.SignupCode
import org.raonpark.chessriend.user.domain.SignupId
import org.raonpark.chessriend.user.port.`in`.SignUpWithEmailUseCase
import org.raonpark.chessriend.user.port.out.AuthMailSender
import org.raonpark.chessriend.user.port.out.EmailSignupRepository
import org.raonpark.chessriend.user.port.out.PasswordHasher
import org.springframework.stereotype.Service
import java.time.Clock

@Service
class EmailSignupService(
    private val emailSignupRepository: EmailSignupRepository,
    private val passwordHasher: PasswordHasher,
    private val mailSender: AuthMailSender,
    private val mailLimiter: AuthMailLimiter,
    private val codeLimiter: SignupCodeLimiter,
    private val accountWriter: EmailAccountWriter,
    private val clock: Clock,
) : SignUpWithEmailUseCase {

    override suspend fun start(email: EmailAddress, password: Password, network: ClientNetwork): SignupId {
        mailLimiter.acquire(email.value, network)

        val now = clock.instant()
        val signupId = SignupId.generate()
        val code = SignupCode.generate()
        emailSignupRepository.deleteCreatedBefore(now - EmailSignup.RETENTION)
        emailSignupRepository.insert(
            EmailSignup(
                idHash = signupId.hash(),
                email = email.value,
                passwordHash = passwordHasher.hash(password),
                codeHash = code.hash(signupId),
                codeExpiresAt = now + SignupCode.TTL,
            ),
        )
        mailSender.sendSignupCode(email.value, code)
        mailLimiter.sent(email.value)
        return signupId
    }

    override suspend fun resendCode(signupId: SignupId, network: ClientNetwork) {
        val email = emailSignupRepository.findEmail(signupId.hash()) ?: throw SignupUnavailableException()
        mailLimiter.acquire(email, network)

        val code = SignupCode.generate()
        // 보내는 동안 요청이 끊겨도(새로고침 등) 끝까지 한다 — 메일은 갔는데 저장하지 못하면 새로 받은 코드가 맞지 않는다
        withContext(NonCancellable) {
            // 보낸 뒤에 바꾼다 — 발송에 실패하면 이미 받은 코드를 계속 쓸 수 있다
            mailSender.sendSignupCode(email, code)
            emailSignupRepository.replaceCode(signupId.hash(), code.hash(signupId), clock.instant() + SignupCode.TTL)
            mailLimiter.sent(email)
        }
    }

    override suspend fun verify(signupId: SignupId, code: SignupCode, network: ClientNetwork): LoginTokens {
        val signup = emailSignupRepository.takeAttempt(signupId.hash(), clock.instant(), SignupCode.MAX_FAILURES)
            ?: throw SignupUnavailableException()
        codeLimiter.acquire(signup.email, network)
        if (!signup.matches(code, signupId)) {
            // 마지막 기회까지 틀렸으면 다시 입력해도 소용없다
            throw if (signup.attempts >= SignupCode.MAX_FAILURES) SignupUnavailableException() else SignupCodeMismatchException()
        }
        return accountWriter.completeSignup(signup) ?: throw EmailAlreadyRegisteredException()
    }
}
