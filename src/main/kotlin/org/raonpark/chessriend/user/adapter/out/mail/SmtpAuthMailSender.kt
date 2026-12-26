package org.raonpark.chessriend.user.adapter.out.mail

import jakarta.mail.MessagingException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.raonpark.chessriend.shared.exception.MailDeliveryException
import org.raonpark.chessriend.user.application.AuthProperties
import org.raonpark.chessriend.user.domain.PasswordResetToken
import org.raonpark.chessriend.user.domain.SignupCode
import org.raonpark.chessriend.user.port.out.AuthMailSender
import org.springframework.mail.MailException
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.MimeMessageHelper
import org.springframework.stereotype.Component
import java.net.URI

/** 인증 메일을 SMTP 로 보낸다. SMTP 통신은 블로킹이라 IO 스레드에서 한다 */
@Component
class SmtpAuthMailSender(
    private val mailSender: JavaMailSender,
    private val properties: AuthProperties,
) : AuthMailSender {

    override suspend fun sendSignupCode(email: String, code: SignupCode) {
        val title = "인증 코드"
        val notes = listOf("${SignupCode.TTL.toMinutes()}분 동안 쓸 수 있습니다.", "가입한 적이 없다면 이 메일을 무시해 주세요.")
        send(
            to = email,
            subject = "Chessriend $title ${code.value}",
            text = "$title: ${code.value}\n\n${notes.joinToString("\n")}\n",
            html = AuthMailHtml.signupCode(title, code, notes),
        )
    }

    override suspend fun sendPasswordResetLink(email: String, link: URI) {
        val title = "비밀번호 재설정"
        val label = "새 비밀번호 정하기"
        val notes = listOf("${PasswordResetToken.TTL.toMinutes()}분 동안 한 번만 쓸 수 있습니다.", "요청한 적이 없다면 이 메일을 무시해 주세요.")
        send(
            to = email,
            subject = "Chessriend $title",
            text = "$label\n$link\n\n${notes.joinToString("\n")}\n",
            html = AuthMailHtml.link(title, label, link, notes),
        )
    }

    private suspend fun send(to: String, subject: String, text: String, html: String) {
        if (properties.mailFrom.isBlank()) throw MailDeliveryException("MAIL_USERNAME (or MAIL_FROM) is not configured")
        try {
            val message = mailSender.createMimeMessage()
            MimeMessageHelper(message, true, Charsets.UTF_8.name()).apply {
                setFrom(properties.mailFrom, SENDER_NAME)
                setTo(to)
                setSubject(subject)
                setText(text, html)
            }
            withContext(Dispatchers.IO) { mailSender.send(message) }
        } catch (e: MailException) {
            throw deliveryFailed(e, to)
        } catch (e: MessagingException) {
            throw deliveryFailed(e, to)
        }
    }

    /** SMTP 오류 글에는 받는 주소가 섞여 있다. 로그에 이메일이 남지 않게 가린 글만 넘기고 원래 예외는 붙이지 않는다 */
    private fun deliveryFailed(e: Exception, to: String): MailDeliveryException {
        val causes = generateSequence<Throwable>(e) { it.cause }.take(MAX_CAUSES)
            .joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message}" }
        return MailDeliveryException("SMTP delivery failed. ${causes.replace(to, "***", ignoreCase = true)}")
    }

    companion object {
        private const val SENDER_NAME = "Chessriend"
        private const val MAX_CAUSES = 5
    }
}
