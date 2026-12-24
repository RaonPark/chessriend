package org.raonpark.chessriend.game.adapter.out.engine

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.raonpark.chessriend.game.domain.EvalScore
import org.raonpark.chessriend.game.domain.analysis.CandidateAnalysis
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.domain.analysis.PositionEvalKey
import org.raonpark.chessriend.game.port.out.PositionEvalCache
import org.raonpark.chessriend.shared.exception.EngineBusyException
import java.util.concurrent.atomic.AtomicInteger

class StockfishEngineProtectionTest : DescribeSpec({

    class FakeEngineProcess(
        var alive: Boolean = true,
        var readyResult: Boolean = true,
        var completed: Boolean = true,
    ) : EngineProcess {
        var closed = false
        var ensureReadyCalls = 0

        override val isAlive: Boolean get() = alive

        override suspend fun evaluate(
            fen: String,
            depth: Int,
            timeoutMs: Long,
            searchMoves: List<String>,
        ): EngineSearchResult = EngineSearchResult(
            eval = PositionEval(EvalScore(20, null), EvalScore(10, null), "e2e4"),
            completed = completed,
        )

        override suspend fun analyzeLines(fen: String, depth: Int, timeoutMs: Long): CandidateAnalysis =
            error("not used by the analysis pool")

        override suspend fun ensureReady(timeoutMs: Long): Boolean {
            ensureReadyCalls++
            return readyResult
        }

        override fun close() {
            closed = true
            alive = false
        }
    }

    describe("StockfishEnginePool Bulkhead 및 복구") {
        it("대기 타임아웃을 넘기면 EngineBusyException 으로 빠르게 실패한다") {
            val registry = SimpleMeterRegistry()
            val props = ChessEngineProperties(poolSize = 1, maxWaitingRequests = 4, acquireTimeoutMs = 50)
            val pool = StockfishEnginePool(props, registry) { FakeEngineProcess() }
            val hold = CompletableDeferred<Unit>()
            val acquired = CompletableDeferred<Unit>()

            try {
                coroutineScope {
                    val holder = async {
                        pool.borrow {
                            acquired.complete(Unit)
                            hold.await()
                        }
                    }
                    acquired.await()

                    shouldThrow<EngineBusyException> {
                        pool.borrow { "never" }
                    }

                    hold.complete(Unit)
                    holder.await()
                }
                registry.counter(StockfishEnginePool.METRIC_POOL_REJECTED, "reason", "acquire_timeout").count() shouldBe 1.0
            } finally {
                pool.destroy()
            }
        }

        it("최대 대기열(maxWaitingRequests)을 초과하면 즉시 EngineBusyException 을 던진다") {
            val registry = SimpleMeterRegistry()
            val props = ChessEngineProperties(poolSize = 1, maxWaitingRequests = 1, acquireTimeoutMs = 2_000)
            val pool = StockfishEnginePool(props, registry) { FakeEngineProcess() }
            val hold = CompletableDeferred<Unit>()
            val acquired = CompletableDeferred<Unit>()

            try {
                coroutineScope {
                    val holder = async {
                        pool.borrow {
                            acquired.complete(Unit)
                            hold.await()
                        }
                    }
                    acquired.await()

                    val waiter = async {
                        pool.borrow { "ok" }
                    }
                    // waiter 가 대기열 1칸을 점유할 때까지 잠깐 대기
                    delay(30)

                    shouldThrow<EngineBusyException> {
                        pool.borrow { "overflow" }
                    }

                    hold.complete(Unit)
                    holder.await()
                    waiter.await() shouldBe "ok"
                }
                registry.counter(StockfishEnginePool.METRIC_POOL_REJECTED, "reason", "queue_full").count() shouldBe 1.0
            } finally {
                pool.destroy()
            }
        }

        it("오류 발생 시 ensureReady 가 성공하면 프로세스를 재생성하지 않고 재사용한다") {
            val registry = SimpleMeterRegistry()
            val spawns = AtomicInteger(0)
            val proc = FakeEngineProcess(alive = true, readyResult = true)
            val props = ChessEngineProperties(poolSize = 1)
            val pool = StockfishEnginePool(props, registry) {
                spawns.incrementAndGet()
                proc
            }

            try {
                shouldThrow<IllegalStateException> {
                    pool.borrow { throw IllegalStateException("search aborted") }
                }
                proc.ensureReadyCalls shouldBe 1
                spawns.get() shouldBe 1
                registry.counter(StockfishEnginePool.METRIC_RESPAWN).count() shouldBe 0.0
            } finally {
                pool.destroy()
            }
        }

        it("프로세스가 응답하지 않으면(ensureReady=false) 새 프로세스로 교체한다") {
            val registry = SimpleMeterRegistry()
            val spawns = AtomicInteger(0)
            val firstProc = FakeEngineProcess(alive = true, readyResult = false)
            val secondProc = FakeEngineProcess(alive = true, readyResult = true)
            val props = ChessEngineProperties(poolSize = 1)
            val pool = StockfishEnginePool(props, registry) {
                if (spawns.incrementAndGet() == 1) firstProc else secondProc
            }

            try {
                shouldThrow<IllegalStateException> {
                    pool.borrow { throw IllegalStateException("hung") }
                }
                firstProc.closed shouldBe true
                spawns.get() shouldBe 2
                registry.counter(StockfishEnginePool.METRIC_RESPAWN).count() shouldBe 1.0
            } finally {
                pool.destroy()
            }
        }
    }

    describe("StockfishEngineAdapter 캐시 연동") {
        it("캐시 적중 시 엔진 풀을 호출하지 않고 캐시 값을 돌려준다") {
            val registry = SimpleMeterRegistry()
            val props = ChessEngineProperties(poolSize = 1, multiPv = 2)
            val spawns = AtomicInteger(0)
            val pool = StockfishEnginePool(props, registry) {
                spawns.incrementAndGet()
                FakeEngineProcess()
            }
            val cache = mockk<PositionEvalCache>()
            val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
            val expectedKey = PositionEvalKey.from(fen, 18, 2)
            val cached = PositionEval(EvalScore(42, null), EvalScore(10, null), "c7c5")
            coEvery { cache.get(expectedKey) } returns cached

            val adapter = StockfishEngineAdapter(pool, props, cache, registry)
            try {
                adapter.evaluate(fen, 18) shouldBe cached
                spawns.get() shouldBe 0
            } finally {
                pool.destroy()
            }
        }

        it("캐시 미스 시 엔진으로 평가하고 결과를 캐시에 저장한다") {
            val registry = SimpleMeterRegistry()
            val props = ChessEngineProperties(poolSize = 1, multiPv = 2)
            val pool = StockfishEnginePool(props, registry) { FakeEngineProcess() }
            val cache = mockk<PositionEvalCache>(relaxUnitFun = true)
            val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
            val expectedKey = PositionEvalKey.from(fen, 18, 2)
            coEvery { cache.get(expectedKey) } returns null

            val adapter = StockfishEngineAdapter(pool, props, cache, registry)
            try {
                val result = adapter.evaluate(fen, 18)
                result.bestMove shouldBe "e2e4"
                coVerify(exactly = 1) { cache.put(expectedKey, result) }
            } finally {
                pool.destroy()
            }
        }

        it("시간 초과로 depth 전에 멈춘 결과는 돌려주되 캐시에 저장하지 않는다") {
            val registry = SimpleMeterRegistry()
            val props = ChessEngineProperties(poolSize = 1, multiPv = 2)
            val pool = StockfishEnginePool(props, registry) { FakeEngineProcess(completed = false) }
            val cache = mockk<PositionEvalCache>(relaxUnitFun = true)
            coEvery { cache.get(any()) } returns null

            val adapter = StockfishEngineAdapter(pool, props, cache, registry)
            try {
                adapter.evaluate("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", 18).bestMove shouldBe "e2e4"
                coVerify(exactly = 0) { cache.put(any(), any()) }
            } finally {
                pool.destroy()
            }
        }
    }
})
