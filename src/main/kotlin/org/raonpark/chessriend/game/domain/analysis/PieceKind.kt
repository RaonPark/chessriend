package org.raonpark.chessriend.game.domain.analysis

/**
 * 분류 로직에서 쓰는 기물 종류(도메인 전용, 외부 라이브러리와 무관).
 */
enum class PieceKind {
    PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING
}

/**
 * 한 수의 희생 판정 컨텍스트 (프론트 classification.ts 의 MoveContext 대응).
 *
 * @property piece 이동한 기물
 * @property captured 포획한 기물 (없으면 null)
 * @property isAtRisk 희생인지 — 그 칸의 교환에서 손해를 보는지 ([MoveClassifier.isSacrifice])
 */
data class MoveContext(
    val piece: PieceKind,
    val captured: PieceKind?,
    val isAtRisk: Boolean,
    /** 둔 수의 UCI 표기 (엔진 1순위 수와 비교용). 알 수 없으면 null */
    val uci: String? = null,
)
