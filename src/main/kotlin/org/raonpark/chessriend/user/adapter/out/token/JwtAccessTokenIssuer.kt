package org.raonpark.chessriend.user.adapter.out.token

import org.raonpark.chessriend.user.domain.AccessToken
import org.raonpark.chessriend.user.port.out.AccessTokenIssuer
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.stereotype.Component
import java.time.Clock

/** 액세스 토큰에는 사용자 ID(`sub`)와 시각만 담는다. 이메일·닉네임은 `/api/users/me` 가 DB에서 읽는다 */
@Component
class JwtAccessTokenIssuer(
    private val encoder: JwtEncoder,
    private val clock: Clock,
) : AccessTokenIssuer {

    override fun issue(userId: Long): AccessToken {
        val now = clock.instant()
        val claims = JwtClaimsSet.builder()
            .subject(userId.toString())
            .issuedAt(now)
            .expiresAt(now + AccessToken.TTL)
            .build()
        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        return AccessToken(encoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue)
    }
}
