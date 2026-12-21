package org.raonpark.chessriend.game.domain

/** 오프닝 이름별 게임 수 (DB 집계 결과) */
data class OpeningCount(val name: String, val count: Long)

/**
 * LNB "오프닝별" 2단계 묶음 — 패밀리와 그 아래 변화별 게임 수.
 * 이름 "Family: Variation, Sub" 의 앞 두 단계로 묶는다(하위 변화는 변화에 합친다). ECO 는 쓰지 않는다
 * — 같은 이름이 여러 ECO 에 걸치기 때문(예: Evans Gambit C51/C52).
 */
data class OpeningFamilyCount(
    val family: String,
    val count: Long,
    val variations: List<OpeningVariationCount>,
) {
    companion object {
        /**
         * - 패밀리: 게임 많은 순, 같으면 이름 순
         * - 변화: 게임 많은 순, 같으면 이름 순. 변화 이름이 없는 게임(기본형)은 맨 끝
         */
        fun groupOf(counts: List<OpeningCount>): List<OpeningFamilyCount> =
            counts.groupBy { Opening.familyOf(it.name) }
                .map { (family, rows) ->
                    val variations = rows.groupBy { Opening.variationOf(it.name) }
                        .map { (variation, sameVariation) -> OpeningVariationCount(variation, sameVariation.sumOf { it.count }) }
                        .sortedWith(
                            compareBy<OpeningVariationCount> { it.variation == null }
                                .thenByDescending { it.count }
                                .thenBy { it.variation },
                        )
                    OpeningFamilyCount(family, variations.sumOf { it.count }, variations)
                }
                .sortedWith(compareByDescending<OpeningFamilyCount> { it.count }.thenBy { it.family })
    }
}

/** [variation] 이 null 이면 변화 이름 없이 패밀리 이름만 붙은 게임(기본형) */
data class OpeningVariationCount(val variation: String?, val count: Long)

/** LNB "오프닝별" 선택 — 오프닝 이름 "Family: Variation, Sub" 의 어느 단계로 거를지 */
sealed interface OpeningFilter {
    val family: String

    /** 오프닝 표에서 이 선택의 대표 라인을 찾을 이름 — 패밀리·기본형은 패밀리 이름, 변화는 "Family: Variation" */
    val lineName: String

    /** 패밀리 전체 — "Italian Game" 과 "Italian Game: …" */
    data class Family(override val family: String) : OpeningFilter {
        override val lineName: String get() = family
    }

    /** 한 변화와 그 하위 변화 — "Italian Game: Two Knights Defense" 와 "Italian Game: Two Knights Defense, …" */
    data class Variation(override val family: String, val variation: String) : OpeningFilter {
        override val lineName: String get() = "$family: $variation"
    }

    /** 변화 이름이 없는 게임(기본형) — 이름이 패밀리 이름 그대로("Italian Game")인 것 */
    data class Base(override val family: String) : OpeningFilter {
        override val lineName: String get() = family
    }

    companion object {
        /**
         * 요청 파라미터 → 선택. 패밀리가 없으면 null(오프닝 조건 없음).
         * 패밀리 없이 변화/기본형만 오거나, 변화와 기본형이 함께 오면 [IllegalArgumentException].
         */
        fun of(family: String?, variation: String?, base: Boolean): OpeningFilter? {
            val familyName = family?.trim()?.ifEmpty { null }
            val variationName = variation?.trim()?.ifEmpty { null }
            if (familyName == null) {
                require(variationName == null && !base) { "오프닝 바리에이션이나 기본형으로 거르려면 오프닝(openingFamily)도 필요합니다." }
                return null
            }
            require(variationName == null || !base) { "오프닝 바리에이션과 기본형은 함께 고를 수 없습니다." }
            return when {
                base -> Base(familyName)
                variationName != null -> Variation(familyName, variationName)
                else -> Family(familyName)
            }
        }
    }
}
