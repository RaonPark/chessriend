package org.raonpark.chessriend.game.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.Runs
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.test.runTest
import org.raonpark.chessriend.game.adapter.out.engine.ChessEngineProperties
import org.raonpark.chessriend.game.domain.*
import org.raonpark.chessriend.game.domain.analysis.AnalysisBlockReason
import org.raonpark.chessriend.game.domain.analysis.AnalysisProgress
import org.raonpark.chessriend.game.domain.analysis.AnalysisRequester
import org.raonpark.chessriend.shared.domain.ClientNetwork
import org.raonpark.chessriend.game.domain.analysis.PositionEval
import org.raonpark.chessriend.game.port.`in`.SchedulePuzzleGenerationUseCase
import org.raonpark.chessriend.game.port.out.ChessEngine
import org.raonpark.chessriend.game.port.out.ChessRules
import org.raonpark.chessriend.game.port.out.GameAnalysisRepository
import org.raonpark.chessriend.game.port.out.GameRepository
import org.raonpark.chessriend.shared.exception.AnalysisLimitExceededException
import org.raonpark.chessriend.shared.exception.EngineBusyException
import org.raonpark.chessriend.shared.exception.GameNotFoundException
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RunGameAnalysisServiceTest : DescribeSpec({

    val gameRepository = mockk<GameRepository>()
    val chessEngine = mockk<ChessEngine>()
    val chessRules = mockk<ChessRules>()
    val analysisRepository = mockk<GameAnalysisRepository>()
    val props = ChessEngineProperties(depth = 18)

    val puzzleScheduler = mockk<SchedulePuzzleGenerationUseCase>(relaxed = true)

    val visitor = AnalysisRequester(VisitorId(UUID.randomUUID()), ClientNetwork("203.0.113.1"))
    val other = AnalysisRequester(VisitorId(UUID.randomUUID()), ClientNetwork("203.0.113.2"))

    fun service(limiter: AnalysisLimiter = AnalysisLimiter(AnalysisLimitProperties())) = RunGameAnalysisService(
        gameRepository, chessEngine, chessRules, analysisRepository, props, puzzleScheduler, limiter, AnalysisActivity(props),
    )

    fun game(id: Long) = Game(
        id = id,
        source = GameSource.LICHESS,
        sourceGameId = "src-$id",
        ownerUsername = "u",
        players = Players(Player("W", 1500), Player("B", 1500)),
        moves = listOf(
            Move(1, Color.WHITE, "e4", "", null, null),
            Move(1, Color.BLACK, "e5", "", null, null),
        ),
        result = GameResult.DRAW,
        timeControl = TimeControl(10.minutes, 0.seconds, TimeCategory.RAPID),
        opening = null,
        pgn = "1. e4 e5 1/2-1/2",
        playedAt = Instant.now(),
        importedAt = Instant.now(),
    )

    /**
     * 진행 중인 분석에 합류한 순간을 [joined] 로 알린다. 합류하면 지금까지의 진행률을 바로 받으므로 첫 이벤트가 곧 합류다.
     * 그래서 엔진은 첫 장면(fen0)이 아니라 진행률이 하나 나온 뒤(fen1)에 멈춰 둔다.
     */
    fun Flow<AnalysisProgress>.signalJoined(joined: CompletableDeferred<Unit>) = onEach { joined.complete(Unit) }

    beforeEach {
        clearMocks(gameRepository, chessEngine, chessRules, analysisRepository, puzzleScheduler)
        coEvery { gameRepository.findById(any()) } answers { game(firstArg()) }
        every { chessRules.reconstructFens(any()) } returns listOf("fen0", "fen1")
        every { chessRules.analyzeMove(any(), any()) } returns null
        coEvery { analysisRepository.findByGameId(any()) } returns null
        coEvery { analysisRepository.existsByGameId(any()) } returns false
        coEvery { analysisRepository.save(any(), any()) } answers { secondArg() }
        coEvery { chessEngine.evaluate(any(), 18) } returns PositionEval(EvalScore(20, null))
        every { puzzleScheduler.schedule(any()) } just Runs
    }

    describe("runAnalysis") {
        it("게임이 없으면 GameNotFoundException") {
            coEvery { gameRepository.findById(999L) } returns null

            shouldThrow<GameNotFoundException> {
                service().runAnalysis(999L, visitor).toList()
            }
        }

        it("포지션별 진행률을 emit 하고 분석을 저장한 뒤 완료를 emit") {
            val fens = listOf("fen0", "fen1", "fen2")
            coEvery { gameRepository.findById(1L) } returns game(1L)
            every { chessRules.reconstructFens(listOf("e4", "e5")) } returns fens
            coEvery { chessEngine.evaluate("fen0", 18) } returns PositionEval(EvalScore(20, null))
            coEvery { chessEngine.evaluate("fen1", 18) } returns PositionEval(EvalScore(15, null))
            coEvery { chessEngine.evaluate("fen2", 18) } returns PositionEval(EvalScore(25, null))
            every { chessRules.analyzeMove(any(), any()) } returns null
            coEvery { analysisRepository.save(eq(1L), any()) } answers { secondArg() }

            val events = service().runAnalysis(1L, visitor).toList()

            // 3 progress + 1 complete
            events.size shouldBe 4
            (events[0] as AnalysisProgress.Progress) shouldBe AnalysisProgress.Progress(1, 3)
            (events[1] as AnalysisProgress.Progress) shouldBe AnalysisProgress.Progress(2, 3)
            (events[2] as AnalysisProgress.Progress) shouldBe AnalysisProgress.Progress(3, 3)

            val completed = events[3].shouldBeInstanceOf<AnalysisProgress.Completed>()
            completed.analysis.depth shouldBe 18
            completed.analysis.evaluations.size shouldBe 2 // 수 2개

            coVerify(exactly = 1) { analysisRepository.save(eq(1L), any()) }
            // 저장 후 퍼즐 생성은 백그라운드로 예약만 한다
            verify(exactly = 1) { puzzleScheduler.schedule(1L) }
        }

        it("동일 게임에 대한 동시 분석 요청은 Single-flight 로 합쳐져 엔진을 한 번만 돌린다") {
            val service = service()
            val gate = CompletableDeferred<Unit>()
            val entered = CompletableDeferred<Unit>()
            val joined = CompletableDeferred<Unit>()
            val fens = listOf("fen0", "fen1")

            coEvery { gameRepository.findById(2L) } returns game(2L)
            every { chessRules.reconstructFens(listOf("e4", "e5")) } returns fens
            coEvery { chessEngine.evaluate("fen0", 18) } returns PositionEval(EvalScore(20, null))
            coEvery { chessEngine.evaluate("fen1", 18) } coAnswers {
                entered.complete(Unit)
                gate.await()
                PositionEval(EvalScore(10, null))
            }
            every { chessRules.analyzeMove(any(), any()) } returns null
            coEvery { analysisRepository.save(eq(2L), any()) } answers { secondArg() }

            val (firstEvents, secondEvents) = coroutineScope {
                val first = async { service.runAnalysis(2L, visitor).toList() }
                entered.await()
                val second = async { service.runAnalysis(2L, other).signalJoined(joined).toList() }
                joined.await()
                gate.complete(Unit)
                first.await() to second.await()
            }

            firstEvents.last().shouldBeInstanceOf<AnalysisProgress.Completed>()
            secondEvents.last().shouldBeInstanceOf<AnalysisProgress.Completed>()
            coVerify(exactly = 1) { chessEngine.evaluate("fen0", 18) }
            coVerify(exactly = 1) { chessEngine.evaluate("fen1", 18) }
            coVerify(exactly = 1) { analysisRepository.save(eq(2L), any()) }
        }

        it("진행 중이던 분석이 취소돼도(서버 종료) 그 분석을 기다리던 요청은 멈춰 있지 않고 끝난다") {
            val entered = CompletableDeferred<Unit>()
            coEvery { gameRepository.findById(3L) } returns game(3L)
            every { chessRules.reconstructFens(listOf("e4", "e5")) } returns listOf("fen0", "fen1")
            coEvery { chessEngine.evaluate("fen0", 18) } coAnswers {
                entered.complete(Unit)
                awaitCancellation()
            }
            val local = service()

            val events = coroutineScope {
                val collecting = async { local.runAnalysis(3L, visitor).toList() }
                entered.await()
                local.destroy()
                withTimeoutOrNull(2.seconds) { collecting.await() }
                    ?: run { collecting.cancel(); null }
            }

            events.shouldNotBeNull()
            events.none { it is AnalysisProgress.Completed } shouldBe true
        }

        it("구독자 한 명이 나가도 나머지는 완료까지 받는다 — 먼저 시작한 쪽이 나가도 같다") {
            val service = service()
            val gate = CompletableDeferred<Unit>()
            val entered = CompletableDeferred<Unit>()
            val joined = CompletableDeferred<Unit>()
            coEvery { chessEngine.evaluate("fen1", 18) } coAnswers {
                entered.complete(Unit)
                gate.await()
                PositionEval(EvalScore(20, null))
            }

            val events = coroutineScope {
                val starter = launch { service.runAnalysis(4L, visitor).collect() }
                entered.await()
                val joiner = async { service.runAnalysis(4L, other).signalJoined(joined).toList() }
                joined.await() // 합류가 등록된 뒤에 나가야 한다
                starter.cancelAndJoin()
                gate.complete(Unit)
                withTimeout(2.seconds) { joiner.await() }
            }

            events.last().shouldBeInstanceOf<AnalysisProgress.Completed>()
            coVerify(exactly = 1) { chessEngine.evaluate("fen0", 18) }
            coVerify(exactly = 1) { analysisRepository.save(4L, any()) }
        }

        it("마지막 구독자가 나가면 엔진 작업을 취소하고 저장하지 않는다") {
            val service = service()
            val entered = CompletableDeferred<Unit>()
            val joined = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            coEvery { chessEngine.evaluate("fen1", 18) } coAnswers {
                entered.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }

            coroutineScope {
                val first = launch { service.runAnalysis(5L, visitor).collect() }
                entered.await()
                val second = launch { service.runAnalysis(5L, other).signalJoined(joined).collect() }
                joined.await()
                first.cancelAndJoin()
                cancelled.isCompleted shouldBe false
                second.cancelAndJoin()
                withTimeout(2.seconds) { cancelled.await() }
            }

            coVerify(exactly = 1) { chessEngine.evaluate("fen0", 18) }
            coVerify(exactly = 0) { analysisRepository.save(any(), any()) }
        }

        it("저장된 분석이 있으면 다른 게임을 분석하는 중에도 엔진을 돌리지 않고 바로 돌려준다") {
            val limiter = AnalysisLimiter(AnalysisLimitProperties())
            limiter.acquire(visitor)
            val saved = GameAnalysisData(evaluations = emptyList(), depth = 18, analyzedAt = "2026-12-25T00:00:00Z")
            coEvery { analysisRepository.findByGameId(6L) } returns saved

            service(limiter).runAnalysis(6L, visitor).toList() shouldBe listOf(AnalysisProgress.Completed(saved))

            coVerify(exactly = 0) { chessEngine.evaluate(any(), any()) }
        }
    }

    describe("한도") {
        it("시작한 방문자만 자리를 차지하고, 합류한 방문자는 다른 게임을 시작할 수 있다") {
            val service = service()
            val gate = CompletableDeferred<Unit>()
            val entered = CompletableDeferred<Unit>()
            val joined = CompletableDeferred<Unit>()
            coEvery { chessEngine.evaluate("fen1", 18) } coAnswers {
                entered.complete(Unit)
                gate.await()
                PositionEval(EvalScore(20, null))
            }

            coroutineScope {
                launch { service.runAnalysis(1L, visitor).collect() }
                entered.await()
                launch { service.runAnalysis(1L, other).signalJoined(joined).collect() }
                joined.await()
                service.getAvailability(2L, visitor).blockedBy shouldBe AnalysisBlockReason.CONCURRENT_LIMIT
                service.getAvailability(2L, other).blockedBy.shouldBeNull()
                gate.complete(Unit)
            }
        }

        it("같은 방문자가 같은 게임을 동시에 눌러도 거절하지 않고 한 번만 돌린다") {
            val service = service()
            // 시작 절차가 겹치도록 저장된 분석 조회를 늦춘다
            coEvery { analysisRepository.findByGameId(1L) } coAnswers { delay(50); null }
            val joined = List(3) { CompletableDeferred<Unit>() }
            coEvery { chessEngine.evaluate("fen1", 18) } coAnswers { joined.awaitAll(); PositionEval(EvalScore(20, null)) }

            val results = coroutineScope {
                joined.map { async(Dispatchers.Default) { service.runAnalysis(1L, visitor).signalJoined(it).toList() } }.awaitAll()
            }

            results.forEach { it.last().shouldBeInstanceOf<AnalysisProgress.Completed>() }
            coVerify(exactly = 1) { analysisRepository.save(1L, any()) }
        }

        it("분석이 끝나지 않았는데 다른 게임을 시작하면 거절한다") {
            val service = service()
            val entered = CompletableDeferred<Unit>()
            coEvery { chessEngine.evaluate("fen0", 18) } coAnswers {
                entered.complete(Unit)
                awaitCancellation()
            }

            coroutineScope {
                val running = launch { service.runAnalysis(1L, visitor).collect() }
                entered.await()

                shouldThrow<AnalysisLimitExceededException> { service.runAnalysis(2L, visitor).toList() }
                service.getAvailability(2L, visitor).blockedBy shouldBe AnalysisBlockReason.CONCURRENT_LIMIT
                // 분석 중인 그 게임에는 합류할 수 있다
                service.getAvailability(1L, visitor).blockedBy.shouldBeNull()

                running.cancelAndJoin()
            }
            // 중단하면 엔진이 멈추기를 기다리지 않고 바로 다음 게임을 시작할 수 있다
            service.getAvailability(2L, visitor).blockedBy.shouldBeNull()
        }

        it("완료를 받자마자 다음 게임을 시작할 수 있다") {
            val service = service()
            repeat(20) { i ->
                service.runAnalysis(i + 1L, visitor).toList().last().shouldBeInstanceOf<AnalysisProgress.Completed>()
            }
        }

        it("서버 오류로 실패하면 자리를 돌려준다") {
            val service = service()
            coEvery { chessEngine.evaluate("fen0", 18) } throws EngineBusyException("full")

            shouldThrow<EngineBusyException> { service.runAnalysis(1L, visitor).toList() }

            service.getAvailability(2L, visitor).blockedBy.shouldBeNull()
        }
    }

    describe("getAvailability") {
        it("게임이 없으면 GameNotFoundException") {
            coEvery { gameRepository.findById(999L) } returns null

            shouldThrow<GameNotFoundException> { service().getAvailability(999L, visitor) }
        }

        it("저장된 분석이 있으면 다른 게임을 분석하는 중에도 막지 않는다") {
            val limiter = AnalysisLimiter(AnalysisLimitProperties())
            limiter.acquire(visitor)
            coEvery { analysisRepository.existsByGameId(1L) } returns true

            service(limiter).getAvailability(1L, visitor).blockedBy.shouldBeNull()
        }
    }
})
