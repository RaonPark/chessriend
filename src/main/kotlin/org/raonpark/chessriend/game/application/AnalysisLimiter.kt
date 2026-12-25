package org.raonpark.chessriend.game.application

import org.raonpark.chessriend.game.domain.analysis.AnalysisAvailability
import org.raonpark.chessriend.game.domain.analysis.AnalysisBlockReason
import org.raonpark.chessriend.game.domain.analysis.AnalysisRequester
import org.raonpark.chessriend.shared.exception.AnalysisLimitExceededException
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Component
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 게임 분석 한도 — 방문자와 IP 마다 동시에 진행하는 분석 수를 센다([AnalysisLimitProperties]).
 * 한 사람이 엔진 자리를 다 차지하지 않게 할 뿐, 분석할 수 있는 게임 수는 제한하지 않는다.
 *
 * 이 서버 메모리에 둔다(분석 합치기와 엔진 풀도 서버마다 따로다).
 */
@Component
@EnableConfigurationProperties(AnalysisLimitProperties::class)
class AnalysisLimiter(
    private val props: AnalysisLimitProperties,
) {
    /** 한 요청이 함께 지켜야 하는 한도 하나(방문자 또는 IP) */
    private data class Scope(val key: String, val concurrent: Int)

    private val lock = Any()
    private val running = HashMap<String, Int>()

    fun availability(requester: AnalysisRequester): AnalysisAvailability {
        val hasSlot = synchronized(lock) { hasFreeSlot(scopesOf(requester)) }
        return AnalysisAvailability(blockedBy = if (hasSlot) null else AnalysisBlockReason.CONCURRENT_LIMIT)
    }

    /**
     * 분석 1회를 시작할 자리를 얻는다. 한도를 넘으면 [AnalysisLimitExceededException].
     * 받은 [Permit] 은 분석이 어떻게 끝나든 [Permit.releaseSlot] 해야 한다.
     */
    fun acquire(requester: AnalysisRequester): Permit {
        val scopes = scopesOf(requester)
        synchronized(lock) {
            if (!hasFreeSlot(scopes)) {
                throw AnalysisLimitExceededException(AnalysisBlockReason.CONCURRENT_LIMIT.name, RETRY_AFTER_SECONDS)
            }
            scopes.forEach { running.merge(it.key, 1, Int::plus) }
        }
        return Permit(scopes.map { it.key })
    }

    /** 시작한 분석 1회의 자리 */
    inner class Permit internal constructor(private val slotKeys: List<String>) {
        private val released = AtomicBoolean(false)

        /** 자리를 반납한다. 여러 번 불러도 한 번만 처리한다 */
        fun releaseSlot() {
            if (!released.compareAndSet(false, true)) return
            synchronized(lock) {
                // 0이 되면 항목을 지워 방문자 수만큼 쌓이지 않게 한다
                slotKeys.forEach { key -> running.computeIfPresent(key) { _, count -> (count - 1).takeIf { it > 0 } } }
            }
        }
    }

    private fun scopesOf(requester: AnalysisRequester): List<Scope> = listOf(
        Scope("visitor:${requester.visitorId.value}", props.visitorConcurrent),
        Scope("ip:${requester.network.value}", props.ipConcurrent),
    )

    private fun hasFreeSlot(scopes: List<Scope>): Boolean =
        scopes.all { it.concurrent == 0 || running.getOrDefault(it.key, 0) < it.concurrent }

    companion object {
        /** 진행 중인 분석이 언제 끝날지 모르므로 잠깐 뒤에 다시 해 보라고 알린다 */
        private const val RETRY_AFTER_SECONDS = 5L
    }
}
