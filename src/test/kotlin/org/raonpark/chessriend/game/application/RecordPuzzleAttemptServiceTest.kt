package org.raonpark.chessriend.game.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import org.raonpark.chessriend.game.domain.VisitorId
import org.raonpark.chessriend.game.domain.puzzle.PuzzleAttempt
import org.raonpark.chessriend.game.domain.puzzle.PuzzleOutcome
import org.raonpark.chessriend.game.port.out.PuzzleAttemptRepository
import org.raonpark.chessriend.game.port.out.PuzzleRepository
import org.raonpark.chessriend.shared.exception.PuzzleNotFoundException
import java.time.Instant

class RecordPuzzleAttemptServiceTest : DescribeSpec({

    val puzzleRepository = mockk<PuzzleRepository>()
    val attemptRepository = mockk<PuzzleAttemptRepository>()
    val service = RecordPuzzleAttemptService(puzzleRepository, attemptRepository)

    val attempt = PuzzleAttempt(
        visitorId = VisitorId.parse("3f2a8a3c-6a8e-4c43-9a0d-6f1d2a4b5c6d"),
        puzzleId = 7L,
        outcome = PuzzleOutcome.FAILED,
        hintUsed = true,
        attemptedAt = Instant.parse("2026-12-07T12:00:00Z"),
    )

    beforeEach { clearAllMocks() }

    it("퍼즐이 있으면 기록을 맡긴다 (이미 있으면 저장소가 무시)") {
        coEvery { puzzleRepository.existsById(7L) } returns true
        coEvery { attemptRepository.recordFirst(attempt) } returns false

        service.record(attempt)

        coVerify(exactly = 1) { attemptRepository.recordFirst(attempt) }
    }

    it("퍼즐이 없으면 PuzzleNotFoundException") {
        coEvery { puzzleRepository.existsById(7L) } returns false

        shouldThrow<PuzzleNotFoundException> { service.record(attempt) }
        coVerify(exactly = 0) { attemptRepository.recordFirst(any()) }
    }
})
