import type { EvalScore, GameAnalysis, MoveClassification, MoveResponse } from '../types/game'

export interface EvalGraphPoint {
  moveIndex: number
  /** 그 수를 둔 직후 백의 승률 (0~100) */
  whitePercent: number
  classification: MoveClassification | null
}

/**
 * 백 관점 평가 → 백 승률(0~100). 계수는 lichess 승률 곡선과 같다.
 * mate 0은 부호가 없어(UCI) 방금 둔 쪽이 메이트시킨 것으로 본다.
 */
export function whiteWinPercent(score: EvalScore, moverIsWhite: boolean): number {
  if (score.mate != null) {
    if (score.mate === 0) return moverIsWhite ? 100 : 0
    return score.mate > 0 ? 100 : 0
  }
  return 50 + 50 * (2 / (1 + Math.exp(-0.00368208 * (score.cp ?? 0))) - 1)
}

/** 평가 그래프의 점 — 분석된 수마다 하나, 수 순서대로 */
export function evalGraphPoints(analysis: GameAnalysis, moves: MoveResponse[]): EvalGraphPoint[] {
  return analysis.evaluations
    .filter((ev) => moves[ev.moveIndex] != null)
    .map((ev) => ({
      moveIndex: ev.moveIndex,
      whitePercent: whiteWinPercent(ev.evalAfter, moves[ev.moveIndex].color === 'WHITE'),
      classification: ev.classification,
    }))
    .sort((a, b) => a.moveIndex - b.moveIndex)
}

/** 평가를 백 관점 글자로: +0.4, −2.3, M3, −M2, mate 0은 # */
export function formatEvalScore(score: EvalScore): string {
  if (score.mate != null) {
    if (score.mate === 0) return '#'
    return `${score.mate < 0 ? '−' : ''}M${Math.abs(score.mate)}`
  }
  const pawns = (score.cp ?? 0) / 100
  const text = Math.abs(pawns).toFixed(1)
  if (text === '0.0') return '0.0'
  return `${pawns < 0 ? '−' : '+'}${text}`
}
