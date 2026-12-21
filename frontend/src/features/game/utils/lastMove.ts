import { Chess } from 'chess.js'

/** 방금 둔 수의 출발·도착 칸. fenBefore에서 san을 둘 수 없으면 null */
export function lastMoveSquares(fenBefore: string | undefined, san: string | undefined): { from: string; to: string } | null {
  if (!fenBefore || !san) return null
  try {
    const move = new Chess(fenBefore).move(san)
    return { from: move.from, to: move.to }
  } catch {
    return null
  }
}
