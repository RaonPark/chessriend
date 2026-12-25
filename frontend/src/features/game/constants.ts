/**
 * 복기 화면 실시간 평가(브라우저 Stockfish)의 상한 — 먼저 닿는 쪽에서 멈춰 발열과 배터리를 아낀다.
 * 표시 전용이라 서버 분석 깊이(`chess.engine.depth`)와 맞추지 않는다.
 */
export const LIVE_EVAL_MAX_DEPTH = 30
export const LIVE_EVAL_MAX_MS = 30_000
