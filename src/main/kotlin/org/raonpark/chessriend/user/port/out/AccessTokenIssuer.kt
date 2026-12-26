package org.raonpark.chessriend.user.port.out

import org.raonpark.chessriend.user.domain.AccessToken

interface AccessTokenIssuer {
    fun issue(userId: Long): AccessToken
}
