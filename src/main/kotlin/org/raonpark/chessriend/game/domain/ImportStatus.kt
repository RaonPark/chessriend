package org.raonpark.chessriend.game.domain

import java.time.Instant
import kotlin.time.Duration

/**
 * 한 (플랫폼, 닉네임)의 가져오기 상태.
 *
 * @property latestGameAt 이 닉네임으로 마지막으로 저장한 게임의 시각. 기간 없이 가져오면 이 시각 이후만 가져온다. 없으면 null
 * @property cooldownRemaining 다시 가져올 수 있을 때까지 남은 시간. 바로 가져올 수 있으면 [Duration.ZERO]
 */
data class ImportStatus(
    val latestGameAt: Instant?,
    val cooldownRemaining: Duration,
) {
    val isCoolingDown: Boolean get() = cooldownRemaining.isPositive()

    /** 남은 쿨다운을 초로 **올려** 센다. 0.2초 남았는데 0초라고 알리면 바로 눌러도 막힌다. */
    val cooldownRemainingSeconds: Long
        get() = if (isCoolingDown) (cooldownRemaining.inWholeMilliseconds + 999) / 1000 else 0
}
