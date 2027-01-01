import type { CSSProperties } from 'react'
import { Chess } from 'chess.js'

/** 체크당한 킹의 칸 (체크메이트 포함). 체크가 아니거나 잘못된 FEN이면 null */
export function checkedKingSquare(fen: string): string | null {
  try {
    const chess = new Chess(fen)
    if (!chess.inCheck()) return null
    return chess.findPiece({ type: 'k', color: chess.turn() })[0] ?? null
  } catch {
    return null
  }
}

/** 체크당한 킹 뒤에서 번지는 붉은빛 — backgroundImage 레이어라 칸 색·선택 표시 위에 겹친다 (moveHints.ts 주석 참고) */
export const CHECK_STYLE: CSSProperties = {
  backgroundImage: 'radial-gradient(circle, rgba(214, 34, 20, 0.95) 0%, rgba(214, 34, 20, 0.85) 45%, rgba(214, 34, 20, 0) 80%)',
}
