package org.raonpark.chessriend.patchnote.domain

/**
 * 패치 노트 버전 `대규모 업데이트.업데이트.패치` (예: `1.2.1`).
 *
 * - 비교는 자리마다 숫자로 한다 — `1.10.0` > `1.9.0`
 * - 종류([type])는 숫자에서 정해진다: `x.0.0` 대규모 업데이트, `x.y.0` 업데이트, 그 밖은 패치
 */
data class PatchVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<PatchVersion> {

    init {
        require(major >= 0 && minor >= 0 && patch >= 0) { "버전 숫자는 0 이상이어야 함: $major.$minor.$patch" }
    }

    val type: PatchType
        get() = when {
            minor == 0 && patch == 0 -> PatchType.MAJOR
            patch == 0 -> PatchType.MINOR
            else -> PatchType.PATCH
        }

    override fun compareTo(other: PatchVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val FORMAT = Regex("""(\d+)\.(\d+)\.(\d+)""")

        /** `"1.2.0"` → [PatchVersion]. 형식이 아니면 [IllegalArgumentException] */
        fun parse(value: String): PatchVersion {
            val match = requireNotNull(FORMAT.matchEntire(value.trim())) { "버전 형식이 아님 (예: 1.2.0): $value" }
            val (major, minor, patch) = match.destructured.toList().map {
                requireNotNull(it.toIntOrNull()) { "버전 숫자가 너무 큼: $value" }
            }
            return PatchVersion(major, minor, patch)
        }
    }
}

/** 버전 종류 — API로 나간다(프론트 `PatchType`과 1:1, `be-fe-sync.md`) */
enum class PatchType {
    /** `x.0.0` 대규모 업데이트 — 앱 전체가 달라질 때 */
    MAJOR,

    /** `x.y.0` 업데이트 — 새 기능 */
    MINOR,

    /** `x.y.z` 패치 — 버그 수정·판정 조정 */
    PATCH,
}
