import { Chess } from 'chess.js'

const UCI_PATTERN = /^[a-h][1-8][a-h][1-8][qrbn]?$/

/**
 * 복기 화면 주소의 `line` — 쉼표로 구분한 UCI 수순 (퍼즐 → 경기 보러 가기에서 실전에서 놓친 정답 수순).
 * 비었거나 UCI 모양이 아닌 값이 하나라도 있으면 undefined.
 */
export function parseLineParam(raw: string | null): string[] | undefined {
  if (!raw) return undefined
  const moves = raw.split(',')
  return moves.length > 0 && moves.every((m) => UCI_PATTERN.test(m)) ? moves : undefined
}

/** fen 장면에서 UCI 수순을 차례로 둔 SAN·FEN — 둘 수 없는 수가 나오면 그 앞까지 */
export function playUciLine(fen: string, ucis: string[]): { sans: string[]; fens: string[] } {
  const chess = new Chess(fen)
  const sans: string[] = []
  const fens: string[] = []
  for (const uci of ucis) {
    try {
      const move = chess.move({ from: uci.slice(0, 2), to: uci.slice(2, 4), promotion: uci[4] })
      sans.push(move.san)
      fens.push(chess.fen())
    } catch {
      break
    }
  }
  return { sans, fens }
}
