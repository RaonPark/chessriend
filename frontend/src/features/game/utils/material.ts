/** 잡은 기물 표시용 기물 종류 (킹 제외) — 값이 큰 순 */
export type CapturedPiece = 'q' | 'r' | 'b' | 'n' | 'p'

export interface SideMaterial {
  /** 이 색이 잡은 상대 기물 (값이 큰 순) */
  captured: CapturedPiece[]
  /** 기물 점수로 앞선 만큼 (뒤지거나 같으면 0) */
  lead: number
}

const ORDER: readonly CapturedPiece[] = ['q', 'r', 'b', 'n', 'p']
const START_COUNT: Record<CapturedPiece, number> = { q: 1, r: 2, b: 2, n: 2, p: 8 }
const VALUE: Record<CapturedPiece, number> = { q: 9, r: 5, b: 3, n: 3, p: 1 }

const emptyCount = (): Record<CapturedPiece, number> => ({ q: 0, r: 0, b: 0, n: 0, p: 0 })

/**
 * FEN의 기물 배치에서 백·흑이 잡은 기물과 기물 점수 차이를 구한다.
 * 처음 개수에서 모자란 만큼을 "잡혔다"고 본다 — 승급으로 늘어난 기물은 잡힌 수를 음수로 만들지 않는다(0으로 막음).
 */
export function materialFromFen(fen: string): { white: SideMaterial; black: SideMaterial } {
  const onBoard = { white: emptyCount(), black: emptyCount() }
  for (const ch of fen.split(' ')[0] ?? '') {
    const kind = ch.toLowerCase() as CapturedPiece
    if (!(kind in START_COUNT)) continue
    onBoard[ch === kind ? 'black' : 'white'][kind]++
  }

  const missing = (side: 'white' | 'black') =>
    ORDER.flatMap((kind) => Array<CapturedPiece>(Math.max(0, START_COUNT[kind] - onBoard[side][kind])).fill(kind))
  const points = (side: 'white' | 'black') => ORDER.reduce((sum, kind) => sum + onBoard[side][kind] * VALUE[kind], 0)
  const diff = points('white') - points('black')

  return {
    white: { captured: missing('black'), lead: Math.max(0, diff) },
    black: { captured: missing('white'), lead: Math.max(0, -diff) },
  }
}
