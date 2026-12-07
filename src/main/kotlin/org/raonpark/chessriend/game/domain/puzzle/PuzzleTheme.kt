package org.raonpark.chessriend.game.domain.puzzle

/**
 * 전술 퍼즐 테마. 엔진은 수의 점수만 알 뿐 "왜 좋은 수인지"는 모르므로, 정답 라인을 보드 위에서 따라가며
 * 기물 배치로 판정한다(판정: `PuzzleThemeTagger`, 추크츠방만 엔진 비교). 한 퍼즐에 여러 테마가 붙을 수 있다.
 *
 * 리체스 퍼즐 테마 분류를 따르며, 유인(attraction)과 디코이(decoy)는 같은 테마로 묶는다.
 */
enum class PuzzleTheme {
    /** 정답 라인이 체크메이트로 끝남 */
    CHECKMATE,

    /** 두 기물이 동시에 체크 */
    DOUBLE_CHECK,

    /** 움직인 기물이 아닌, 그 뒤에 있던 기물이 체크 */
    DISCOVERED_CHECK,

    /** 기물이 비켜서며 뒤에 있던 원거리 기물의 공격선이 열림 (디스커버드 체크 포함) */
    DISCOVERED_ATTACK,

    /** 한 기물이 두 개 이상의 목표를 동시에 공격 */
    FORK,

    /** 지켜지지 않은 기물(loose piece)을 잡음 */
    HANGING_PIECE,

    /** 킹에 묶인 기물 — 움직이면 킹이 공격받아 움직일 수 없음 */
    ABSOLUTE_PIN,

    /** 더 비싼 기물에 묶인 기물 — 움직이면 뒤의 기물을 잃음 */
    RELATIVE_PIN,

    /** 비싼 기물을 공격해 비키게 한 뒤 그 뒤의 기물을 잡음 */
    SKEWER,

    /** 상대 기물을 꿰뚫어 그 너머 칸을 공격·수비 */
    X_RAY,

    /** 도망칠 안전한 칸이 없는 기물을 잡음 */
    TRAPPED_PIECE,

    /** 유인(디코이) — 희생으로 상대 기물을 특정 칸으로 끌어들인 뒤 노림 */
    ATTRACTION,

    /** 디플렉션 — 수비 기물을 끌어내 그 기물이 지키던 칸을 노림 */
    DEFLECTION,

    /** 정리 희생 — 칸이나 줄을 비워 다른 기물이 쓰게 함 */
    CLEARANCE,

    /** 간섭 — 상대 수비 기물의 줄 사이에 끼어들어 수비를 끊음 */
    INTERFERENCE,

    /** 사잇수 — 바로 되잡지 않고 더 강한 수를 먼저 둠 */
    INTERMEZZO,

    /** 조용한 수 — 체크·잡기·직접 위협 없이 결정적인 수 */
    QUIET_MOVE,

    /** 추크츠방 — 상대가 둘 수 있는 모든 수가 손해인 상황 */
    ZUGZWANG,
}
