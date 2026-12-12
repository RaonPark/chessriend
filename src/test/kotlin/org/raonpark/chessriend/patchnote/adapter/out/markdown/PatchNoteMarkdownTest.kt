package org.raonpark.chessriend.patchnote.adapter.out.markdown

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.domain.PatchType
import org.raonpark.chessriend.patchnote.domain.PatchVersion
import java.time.LocalDate

class PatchNoteMarkdownTest : DescribeSpec({

    val valid = """
        ---
        version: 1.2.0
        date: 2026-12-12
        title: 오프닝 바리에이션별 보기
        summary: 오프닝 아래에서 바리에이션별로 게임이 나뉘어요.
        ---

        ## ✨ 패치 하이라이트

        본문
    """.trimIndent()

    describe("parse") {
        it("front matter 는 머리로, 나머지는 본문으로") {
            val note = PatchNoteMarkdown.parse(valid, "a.md")

            note.version shouldBe PatchVersion(1, 2, 0)
            note.type shouldBe PatchType.MINOR
            note.date shouldBe LocalDate.of(2026, 12, 12)
            note.title shouldBe "오프닝 바리에이션별 보기"
            note.summary shouldBe "오프닝 아래에서 바리에이션별로 게임이 나뉘어요."
            note.content shouldBe "## ✨ 패치 하이라이트\n\n본문"
        }

        it("값 안의 콜론·백틱은 그대로 둔다 (첫 콜론에서만 나눈다)") {
            val text = valid.replace("summary: 오프닝 아래에서 바리에이션별로 게임이 나뉘어요.", "summary: 탁월수(`!!`) 판정: 바꿨어요.")

            PatchNoteMarkdown.parse(text, "a.md").summary shouldBe "탁월수(`!!`) 판정: 바꿨어요."
        }

        it("Windows 줄바꿈(CRLF)과 BOM 도 읽는다") {
            val note = PatchNoteMarkdown.parse("﻿" + valid.replace("\n", "\r\n"), "a.md")

            note.version shouldBe PatchVersion(1, 2, 0)
            note.content shouldBe "## ✨ 패치 하이라이트\n\n본문"
        }

        it("모르는 키는 무시한다") {
            val text = valid.replace("---\n\n", "author: raon\n---\n\n")

            PatchNoteMarkdown.parse(text, "a.md").title shouldBe "오프닝 바리에이션별 보기"
        }

        it("본문 안의 --- (구분선)은 front matter 끝으로 보지 않는다") {
            val text = "$valid\n\n---\n\n## 🔧 개선"

            PatchNoteMarkdown.parse(text, "a.md").content shouldBe "## ✨ 패치 하이라이트\n\n본문\n\n---\n\n## 🔧 개선"
        }

        it("front matter 가 없으면(옛 형식 # 제목) 파일 이름을 넣어 IllegalArgumentException") {
            val ex = shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.parse("# ♞ Chessriend 패치 노트 — 「전술 퍼즐」 업데이트\n\n> 📅 2026.12.07", "old.md")
            }
            ex.message shouldContain "old.md"
        }

        it("front matter 끝(---)이 없으면 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.parse("---\nversion: 1.0.0\ntitle: 첫 버전\n", "a.md")
            }
        }

        it("필수 키가 빠지면 빠진 키 이름을 알려 준다") {
            val ex = shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.parse(valid.replace("summary: 오프닝 아래에서 바리에이션별로 게임이 나뉘어요.\n", ""), "a.md")
            }
            ex.message shouldContain "summary"
        }

        it("값이 비어 있으면 빠진 것으로 본다") {
            shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.parse(valid.replace("title: 오프닝 바리에이션별 보기", "title:"), "a.md")
            }
        }

        it("'키: 값' 이 아닌 줄이 있으면 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.parse(valid.replace("date: 2026-12-12", "date 2026-12-12"), "a.md")
            }
        }

        it("날짜가 2026.12.12 처럼 점으로 쓰여 있으면 IllegalArgumentException") {
            val ex = shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.parse(valid.replace("date: 2026-12-12", "date: 2026.12.12"), "a.md")
            }
            ex.message shouldContain "date"
        }

        it("버전 형식이 틀리면 IllegalArgumentException") {
            shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.parse(valid.replace("version: 1.2.0", "version: 1.2"), "a.md")
            }
        }
    }

    describe("requireUniqueVersions") {
        fun note(version: String) = PatchNote(PatchVersion.parse(version), LocalDate.of(2026, 12, 12), "제목", "예고", "")

        it("버전이 모두 다르면 통과") {
            PatchNoteMarkdown.requireUniqueVersions(listOf(note("1.2.0"), note("1.2.1")))
        }

        it("빈 목록도 통과") {
            PatchNoteMarkdown.requireUniqueVersions(emptyList())
        }

        it("겹치는 버전이 있으면 그 버전을 알려 준다") {
            val ex = shouldThrow<IllegalArgumentException> {
                PatchNoteMarkdown.requireUniqueVersions(listOf(note("1.2.0"), note("1.2.1"), note("1.2.0")))
            }
            ex.message shouldContain "1.2.0"
        }
    }
})
