package org.raonpark.chessriend.game.domain.analysis

/**
 * 포지션(FEN) 평가 캐시 키.
 *
 * FEN 의 6개 필드 중 수 카운터(halfmove clock · fullmove number)를 제외한
 * 앞 4필드(기물배치 · 차례 · 캐슬링 · 앙파상)만 취해 수순이 달라도 같은 포지션(트랜스포지션)이면
 * 캐시에 적중하도록 정규화한다.
 */
data class PositionEvalKey(
    val fenKey: String,
    val depth: Int,
    val multiPv: Int,
) {
    init {
        require(fenKey.isNotBlank()) { "fenKey must not be blank" }
        require(depth > 0) { "depth must be positive" }
        require(multiPv > 0) { "multiPv must be positive" }
    }

    companion object {
        private const val POSITION_FIELD_COUNT = 4

        fun from(fen: String, depth: Int, multiPv: Int): PositionEvalKey =
            PositionEvalKey(
                fenKey = normalizeFen(fen),
                depth = depth,
                multiPv = multiPv,
            )

        /** FEN 앞 4필드(기물배치·차례·캐슬링·앙파상)만 남겨 정규화한다. */
        fun normalizeFen(fen: String): String {
            val parts = fen.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            require(parts.isNotEmpty()) { "FEN must not be blank" }
            return parts.take(POSITION_FIELD_COUNT).joinToString(" ")
        }
    }
}
