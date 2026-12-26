package org.raonpark.chessriend.user.adapter.out.token

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.reactor.awaitSingle
import org.raonpark.chessriend.user.application.AuthProperties
import org.springframework.security.oauth2.jwt.JwtException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

class JwtAccessTokenIssuerTest : DescribeSpec({

    fun issuer(config: JwtConfig, at: Instant = Instant.now()) =
        JwtAccessTokenIssuer(config.accessTokenEncoder(), Clock.fixed(at, ZoneOffset.UTC))

    val config = JwtConfig(AuthProperties(jwtSecret = "s".repeat(32)))

    it("사용자 ID를 sub 에 담고 15분 뒤 만료된다") {
        val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        val jwt = config.accessTokenDecoder().decode(issuer(config, now).issue(351049825678000128L).value).awaitSingle()

        jwt.subject shouldBe "351049825678000128"
        jwt.expiresAt shouldBe now + Duration.ofMinutes(15)
        jwt.claims.keys shouldBe setOf("sub", "iat", "exp")
    }

    it("만료된 토큰은 받지 않는다") {
        val old = issuer(config, Instant.now() - Duration.ofMinutes(20)).issue(7L)
        shouldThrow<JwtException> { config.accessTokenDecoder().decode(old.value).awaitSingle() }
    }

    it("키를 비우면 실행할 때마다 달라져 다른 실행의 토큰을 받지 않는다") {
        val before = JwtConfig(AuthProperties())
        val after = JwtConfig(AuthProperties())
        shouldThrow<JwtException> { after.accessTokenDecoder().decode(issuer(before).issue(7L).value).awaitSingle() }
    }
})
