package org.raonpark.chessriend.game.domain

/**
 * 게임의 오프닝.
 *
 * 이름은 리체스 오프닝 표 형식 "Family: Variation, Sub-variation" 을 따른다
 * (예: "Italian Game: Two Knights Defense, Modern Bishop's Opening").
 * 표로 판정하지 못한 옛 이름(구분자 없음)은 이름 전체가 [family] 가 된다.
 */
data class Opening(
    val eco: String?,
    val name: String,
) {
    /** 1단계 묶음 — 콜론 앞 (예: "Italian Game") */
    val family: String get() = familyOf(name)

    /** 2단계 묶음 — 콜론 뒤 첫 쉼표까지 (예: "Two Knights Defense"). 변화 이름이 없으면 null */
    val variation: String? get() = variationOf(name)

    companion object {
        fun familyOf(name: String): String = name.substringBefore(':').trim()

        fun variationOf(name: String): String? =
            name.substringAfter(':', "").substringBefore(',').trim().ifEmpty { null }
    }
}
