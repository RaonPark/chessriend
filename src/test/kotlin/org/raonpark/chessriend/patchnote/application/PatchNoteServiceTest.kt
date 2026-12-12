package org.raonpark.chessriend.patchnote.application

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.domain.PatchVersion
import org.raonpark.chessriend.patchnote.port.out.PatchNoteSource
import org.raonpark.chessriend.shared.exception.PatchNoteNotFoundException
import java.time.LocalDate

class PatchNoteServiceTest : DescribeSpec({
    val source = mockk<PatchNoteSource>()
    val service = PatchNoteService(source)

    fun note(version: String) = PatchNote(
        version = PatchVersion.parse(version),
        date = LocalDate.of(2026, 12, 12),
        title = "제목 $version",
        summary = "예고 $version",
        content = "## 본문 $version",
    )

    beforeEach { clearMocks(source) }

    describe("getAll") {
        it("최신 버전부터 — 버전은 숫자로 비교한다(1.10.0 이 1.9.0 보다 앞)") {
            every { source.findAll() } returns listOf(note("1.9.0"), note("1.10.0"), note("1.2.1"), note("2.0.0"))

            service.getAll().map { it.version.toString() } shouldBe listOf("2.0.0", "1.10.0", "1.9.0", "1.2.1")
        }

        it("글이 하나도 없으면 빈 목록") {
            every { source.findAll() } returns emptyList()

            service.getAll().shouldBeEmpty()
        }
    }

    describe("get") {
        it("그 버전의 글") {
            every { source.findAll() } returns listOf(note("1.2.0"), note("1.2.1"))

            service.get(PatchVersion.parse("1.2.0")).content shouldBe "## 본문 1.2.0"
        }

        it("없는 버전이면 PatchNoteNotFoundException") {
            every { source.findAll() } returns listOf(note("1.2.0"))

            shouldThrow<PatchNoteNotFoundException> { service.get(PatchVersion.parse("1.9.0")) }
        }
    }
})
