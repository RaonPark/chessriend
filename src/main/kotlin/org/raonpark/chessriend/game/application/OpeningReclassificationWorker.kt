package org.raonpark.chessriend.game.application

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import org.raonpark.chessriend.game.domain.GameSearchCriteria
import org.raonpark.chessriend.game.port.out.GameRepository
import org.springframework.beans.factory.DisposableBean
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

private val log = KotlinLogging.logger {}

/**
 * 저장된 게임의 오프닝을 리체스 표로 다시 판정한다.
 *
 * - 서버가 뜨면(`chess.opening.reclassify-on-startup`, 기본 true) 백그라운드에서 모든 게임을 한 번 훑는다.
 *   이 기능 전에 가져온 게임(chess.com URL 이름 등)을 표 이름으로 바꾸고, 표 파일을 갱신했을 때도 따라가게 한다.
 * - 판정이 달라진 게임만 오프닝 두 칸(eco, name)을 고친다. 이미 맞으면 쓰지 않는다.
 * - 원래 플랫폼 이름은 저장된 PGN 의 태그(chess.com `ECOUrl`, 리체스 `Opening`)에 남아 있다.
 */
@Component
class OpeningReclassificationWorker(
    private val gameRepository: GameRepository,
    private val openingClassifier: OpeningClassifier,
    @param:Value("\${chess.opening.reclassify-on-startup:true}") private val reclassifyOnStartup: Boolean,
) : DisposableBean {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("opening-reclassification"))

    @EventListener(ApplicationReadyEvent::class)
    fun reclassifyOnStartup() {
        if (!reclassifyOnStartup) return
        scope.launch {
            try {
                reclassifyAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn(e) { "opening reclassification failed" }
            }
        }
    }

    /** 모든 게임을 페이지 단위로 재판정하고, 바뀐 게임 수를 돌려준다 */
    suspend fun reclassifyAll(): Int {
        var offset = 0
        var scanned = 0
        var changed = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val games = gameRepository.findAll(offset, PAGE_SIZE, GameSearchCriteria()).toList()
            for (game in games) {
                val id = game.id ?: continue
                val opening = openingClassifier.classify(game.moves, fallback = game.opening)
                if (opening != game.opening) {
                    gameRepository.updateOpening(id, opening)
                    changed++
                }
            }
            scanned += games.size
            if (games.size < PAGE_SIZE) break
            offset += PAGE_SIZE
        }
        log.info { "opening reclassification done: scanned=$scanned changed=$changed" }
        return changed
    }

    override fun destroy() {
        scope.cancel()
    }

    companion object {
        private const val PAGE_SIZE = 200
    }
}
