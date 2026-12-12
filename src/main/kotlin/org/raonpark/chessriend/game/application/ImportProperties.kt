package org.raonpark.chessriend.game.application

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * 게임 가져오기 설정.
 *
 * @property cooldownSeconds 같은 플랫폼·닉네임 가져오기가 성공한 뒤 다시 가져올 수 있을 때까지의 초.
 *   리체스는 "요청은 한 번에 하나만, 429면 1분 기다리라"고 한다
 */
@ConfigurationProperties(prefix = "chessriend.import")
data class ImportProperties(
    val cooldownSeconds: Long = 60,
) {
    init {
        require(cooldownSeconds > 0) { "chessriend.import.cooldown-seconds must be positive" }
    }
}
