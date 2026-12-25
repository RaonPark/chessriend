package org.raonpark.chessriend.game.application

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.raonpark.chessriend.game.adapter.out.engine.ChessEngineProperties
import kotlin.time.Duration.Companion.seconds

class AnalysisActivityTest : DescribeSpec({

    describe("awaitSpareEngine") {
        it("분석이 풀보다 적으면 기다리지 않는다") {
            val activity = AnalysisActivity(ChessEngineProperties(poolSize = 2))
            activity.started()

            withTimeout(2.seconds) { activity.awaitSpareEngine() }
        }

        it("분석이 풀을 다 쓰면 하나가 끝날 때까지 기다린다") {
            val activity = AnalysisActivity(ChessEngineProperties(poolSize = 2))
            repeat(2) { activity.started() }

            coroutineScope {
                val waiting = async { activity.awaitSpareEngine() }
                delay(100)
                waiting.isCompleted shouldBe false

                activity.finished()
                withTimeout(2.seconds) { waiting.await() }
            }
        }
    }
})
