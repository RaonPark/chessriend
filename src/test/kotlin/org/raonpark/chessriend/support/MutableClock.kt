package org.raonpark.chessriend.support

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration

/** 시간이 흐르는 것을 직접 정하는 시계 */
class MutableClock(initialMillis: Long = 1_000_000L) : Clock() {
    private val now = AtomicLong(initialMillis)

    fun advance(duration: Duration) = advanceMillis(duration.inWholeMilliseconds)

    fun advanceMillis(delta: Long) {
        now.addAndGet(delta)
    }

    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
    override fun instant(): Instant = Instant.ofEpochMilli(now.get())
}
