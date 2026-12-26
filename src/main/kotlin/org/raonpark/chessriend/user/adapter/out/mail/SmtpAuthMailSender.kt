package org.raonpark.chessriend.user.adapter.out.mail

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
        val message = mailSender.createMimeMessage()
        MimeMessageHelper(message, true, Charsets.UTF_8.name()).apply {
            setFrom(properties.mailFrom, SENDER_NAME)
            setTo(to)
            setSubject(subject)
            setText(text, html)
        }
        try {
            withContext(Dispatchers.IO) { mailSender.send(message) }
        } catch (e: MailException) {
            throw MailDeliveryException("SMTP delivery failed (${e.javaClass.simpleName})", e)
        }
    }

    companion object {
        private const val SENDER_NAME = "Chessriend"
    }
}
