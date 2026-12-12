package org.raonpark.chessriend.patchnote.adapter.out.markdown

import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.domain.PatchVersion
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * 패치 노트 마크다운 한 파일 → [PatchNote].
 *
 * 파일 첫머리에 front matter 로 버전·날짜·제목·한 줄 예고를 둔다. 값은 한 줄 `키: 값`(따옴표·여러 줄 없음)이라
 * YAML 라이브러리 없이 읽는다. 그 아래는 본문 마크다운으로 그대로 넘긴다.
 *
 * ```
 * ---
 * version: 1.2.0
 * date: 2026-12-12
 * title: 오프닝 바리에이션별 보기
 * summary: 오프닝 아래에서 바리에이션별로 게임이 나뉘어요.
 * ---
 *
 * ## ✨ 패치 하이라이트
 * ```
 */
internal object PatchNoteMarkdown {

    private const val FENCE = "---"
    private val REQUIRED_KEYS = listOf("version", "date", "title", "summary")

    /** 형식이 틀리면 [IllegalArgumentException] — 메시지에 [name](파일 이름)을 넣는다 */
    fun parse(text: String, name: String): PatchNote {
        val lines = text.removePrefix("﻿").replace("\r\n", "\n").lines()
        require(lines.firstOrNull()?.trim() == FENCE) { "$name: 첫 줄이 front matter 시작(---)이 아님" }
        val end = lines.drop(1).indexOfFirst { it.trim() == FENCE }
            .also { require(it >= 0) { "$name: front matter 끝(---)이 없음" } } + 1

        val header = lines.subList(1, end)
            .filter { it.isNotBlank() }
            .associate { line ->
                val colon = line.indexOf(':')
                require(colon > 0) { "$name: front matter 줄이 '키: 값' 형식이 아님 — $line" }
                line.substring(0, colon).trim() to line.substring(colon + 1).trim()
            }
        val missing = REQUIRED_KEYS.filter { header[it].isNullOrBlank() }
        require(missing.isEmpty()) { "$name: front matter에 ${missing.joinToString()} 없음" }

        return PatchNote(
            version = PatchVersion.parse(header.getValue("version")),
            date = parseDate(header.getValue("date"), name),
            title = header.getValue("title"),
            summary = header.getValue("summary"),
            content = lines.drop(end + 1).joinToString("\n").trim(),
        )
    }

    /** 버전이 겹치면 [IllegalArgumentException] — 어느 글을 열지 정할 수 없다 */
    fun requireUniqueVersions(notes: List<PatchNote>) {
        val duplicates = notes.groupingBy { it.version }.eachCount().filterValues { it > 1 }.keys
        require(duplicates.isEmpty()) { "패치 노트 버전이 겹침: ${duplicates.joinToString()}" }
    }

    private fun parseDate(value: String, name: String): LocalDate = try {
        LocalDate.parse(value)
    } catch (e: DateTimeParseException) {
        throw IllegalArgumentException("$name: date 형식이 아님 (예: 2026-12-12) — $value", e)
    }
}
