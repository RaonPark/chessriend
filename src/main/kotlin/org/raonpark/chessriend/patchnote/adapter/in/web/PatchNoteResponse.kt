package org.raonpark.chessriend.patchnote.adapter.`in`.web

import org.raonpark.chessriend.patchnote.domain.PatchNote
import org.raonpark.chessriend.patchnote.domain.PatchType
import java.time.LocalDate

/** 버전 목록 한 줄 — 본문 없이 */
data class PatchNoteSummaryResponse(
    val version: String,
    val type: PatchType,
    val date: LocalDate,
    val title: String,
    val summary: String,
) {
    companion object {
        fun from(note: PatchNote): PatchNoteSummaryResponse = PatchNoteSummaryResponse(
            version = note.version.toString(),
            type = note.type,
            date = note.date,
            title = note.title,
            summary = note.summary,
        )
    }
}

/** 버전 하나의 패치 노트 — [content]는 머리를 뺀 마크다운 본문 */
data class PatchNoteResponse(
    val version: String,
    val type: PatchType,
    val date: LocalDate,
    val title: String,
    val summary: String,
    val content: String,
) {
    companion object {
        fun from(note: PatchNote): PatchNoteResponse = PatchNoteResponse(
            version = note.version.toString(),
            type = note.type,
            date = note.date,
            title = note.title,
            summary = note.summary,
            content = note.content,
        )
    }
}
