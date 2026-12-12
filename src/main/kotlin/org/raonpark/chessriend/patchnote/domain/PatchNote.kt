package org.raonpark.chessriend.patchnote.domain

import java.time.LocalDate

/**
 * 버전 하나의 패치 노트.
 *
 * @property title 업데이트 이름 (예: 오프닝 바리에이션별 보기)
 * @property summary 한 줄 예고 (예: 오프닝 아래에서 바리에이션별로 게임이 나뉘어요.)
 * @property content 머리(버전·날짜·제목·예고)를 뺀 마크다운 본문
 */
data class PatchNote(
    val version: PatchVersion,
    val date: LocalDate,
    val title: String,
    val summary: String,
    val content: String,
) {
    init {
        require(title.isNotBlank()) { "패치 노트 제목이 비어 있음: $version" }
        require(summary.isNotBlank()) { "패치 노트 한 줄 예고가 비어 있음: $version" }
    }

    val type: PatchType get() = version.type
}
