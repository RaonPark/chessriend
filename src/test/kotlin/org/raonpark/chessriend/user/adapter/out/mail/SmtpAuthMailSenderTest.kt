package org.raonpark.chessriend.user.adapter.out.mail

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import jakarta.mail.Message
import jakarta.mail.MessagingException
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import org.raonpark.chessriend.shared.exception.MailDeliveryException
import org.raonpark.chessriend.user.application.AuthProperties
import org.raonpark.chessriend.user.domain.SignupCode
import org.springframework.mail.MailSendException
import org.springframework.mail.javamail.JavaMailSender
import java.net.URI
import java.util.Properties

class SmtpAuthMailSenderTest : DescribeSpec({
    val smtp = mockk<JavaMailSender>()
    val sender = SmtpAuthMailSender(smtp, AuthProperties(mailFrom = "chess@example.com"))
    val sent = slot<MimeMessage>()

    beforeEach {
        clearMocks(smtp)
        every { smtp.createMimeMessage() } answers { MimeMessage(Session.getInstance(Properties())) }
        every { smtp.send(capture(sent)) } answers { firstArg<MimeMessage>().saveChanges() }
    }

    /** 글자만 있는 판과 HTML 판. 메일 앱이 둘 중 하나를 고른다 */
    fun bodies(part: Part): List<String> = when (val content = part.content) {
        is Multipart -> (0 until content.count).flatMap { bodies(content.getBodyPart(it)) }
        else -> listOf(content.toString())
    }

    describe("sendSignupCode") {
        it("제목과 두 본문에 코드를 넣어 받는 사람에게만 보낸다") {
            sender.sendSignupCode("alice@example.com", SignupCode("018203"))

            val message = sent.captured
            message.subject shouldBe "Chessriend 인증 코드 018203"
            message.allRecipients.toList() shouldBe listOf(InternetAddress("alice@example.com"))
            message.getRecipients(Message.RecipientType.TO).size shouldBe 1
            (message.from.single() as InternetAddress).let {
                it.address shouldBe "chess@example.com"
                it.personal shouldBe "Chessriend"
            }
            bodies(message).let { bodies ->
                bodies.size shouldBe 2
                bodies.forEach {
                    // HTML 판은 숫자마다 태그가 있다. 태그를 뺀 글자가 붙어 있어야 복사한 코드도 붙어 나온다
                    it.replace(Regex("<[^>]+>"), "") shouldContain "018203"
                    it shouldContain "10분 동안"
                }
            }
        }
    }

    describe("sendPasswordResetLink") {
        it("두 본문에 링크를 그대로 넣는다") {
            val link = "https://chess.example/reset-password#token=aB3-_x"
            sender.sendPasswordResetLink("alice@example.com", URI.create(link))
            sent.captured.subject shouldBe "Chessriend 비밀번호 재설정"
            bodies(sent.captured).forEach {
                it shouldContain link
                it shouldContain "30분 동안"
            }
        }
    }

    describe("실패") {
        it("SMTP 오류는 MailDeliveryException 으로 바꾼다") {
            every { smtp.send(any<MimeMessage>()) } throws MailSendException("connection refused")
            shouldThrow<MailDeliveryException> { sender.sendSignupCode("alice@example.com", SignupCode("418203")) }
        }

        it("오류에 받는 주소를 남기지 않고, 원인은 알아볼 수 있게 한다") {
            val refused = MessagingException("550 5.1.1 <Alice@Example.com> user unknown")
            every { smtp.send(any<MimeMessage>()) } throws MailSendException("failed: alice@example.com", refused)

            val error = shouldThrow<MailDeliveryException> { sender.sendSignupCode("alice@example.com", SignupCode("418203")) }

            error.stackTraceToString().lowercase() shouldNotContain "alice"
            error.message!! shouldContain "550 5.1.1"
        }

        it("메일 라이브러리가 받지 않는 주소도 MailDeliveryException 이고, 그 주소를 남기지 않는다") {
            val error = shouldThrow<MailDeliveryException> { sender.sendSignupCode("alice..b@example.com", SignupCode("418203")) }
            error.stackTraceToString() shouldNotContain "alice"
        }

        it("보내는 주소를 정하지 않았으면 접속하지 않고 실패한다") {
            val unconfigured = SmtpAuthMailSender(smtp, AuthProperties())
            shouldThrow<MailDeliveryException> { unconfigured.sendSignupCode("alice@example.com", SignupCode("418203")) }
            verify(exactly = 0) { smtp.send(any<MimeMessage>()) }
        }
    }
})
