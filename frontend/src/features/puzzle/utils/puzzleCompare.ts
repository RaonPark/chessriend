import { Chess } from 'chess.js'
import { parseUci } from './puzzleSession'

/** 「내 실전과 비교」에서 보드에 띄울 장면 — 퍼즐 시작에서 한 수 둔 뒤 */
export interface ComparePosition {
  fen: string
  from: string
  to: string
  san: string
  /** 기보에 이어 붙일 UCI */
  uci: string
}

export type CompareSide = 'game' | 'solution'

/** 실전에서 둔 수(SAN) 뒤 장면. 둘 수 없는 수면 null (그 버튼은 숨긴다) */
export function playedPosition(fen: string, playedSan: string): ComparePosition | null {
  try {
    const chess = new Chess(fen)
    const move = chess.move(playedSan)
    return { fen: chess.fen(), from: move.from, to: move.to, san: move.san, uci: move.from + move.to + (move.promotion ?? '') }
  } catch {
    return null
  }
}

/** 정답 첫 수(UCI) 뒤 장면 */
export function solutionPosition(fen: string, solution: string[]): ComparePosition | null {
  const first = solution[0]
  if (!first) return null
  try {
    const chess = new Chess(fen)
    const { from, to, promotion } = parseUci(first)
    const move = chess.move({ from, to, promotion })
    return { fen: chess.fen(), from: move.from, to: move.to, san: move.san, uci: move.from + move.to + (move.promotion ?? '') }
  } catch {
    return null
  }
}
