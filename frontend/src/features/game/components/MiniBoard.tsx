import { defaultPieces } from 'react-chessboard'

interface MiniBoardProps {
  /** FEN (기물 배치 부분만 쓴다) */
  fen: string
  /** true면 흑이 아래 (내가 흑으로 둔 게임) */
  flipped?: boolean
  className?: string
}

/**
 * 목록용 작은 보드 — 칸 64개를 그리드로 놓고 복기 화면과 같은 기물(react-chessboard 기본 cburnett)을 얹는다.
 * 움직이지 않는 그림이라 react-chessboard 본체를 띄우지 않는다. 장식이라 읽기 도구에서는 건너뛴다
 */
export function MiniBoard({ fen, flipped = false, className = '' }: MiniBoardProps) {
  const squares = parsePlacement(fen)
  const ordered = flipped ? [...squares].reverse() : squares

  return (
    <div aria-hidden className={`grid aspect-square grid-cols-8 overflow-hidden ${className}`}>
      {ordered.map(({ index, piece }) => {
        const light = (Math.floor(index / 8) + (index % 8)) % 2 === 0
        return (
          <span key={index} className={`relative ${light ? 'bg-board-light' : 'bg-board-dark'}`}>
            {piece && <span className="absolute inset-0">{defaultPieces[piece]?.()}</span>}
          </span>
        )
      })}
    </div>
  )
}

/** FEN 배치 → a8부터 h1까지 64칸 (기물 키는 react-chessboard 형식 "wP"·"bK") */
function parsePlacement(fen: string): { index: number; piece: string | null }[] {
  const squares: { index: number; piece: string | null }[] = []
  for (const ch of (fen.split(' ')[0] ?? '').replaceAll('/', '')) {
    if (/\d/.test(ch)) {
      for (let k = 0; k < Number(ch); k++) squares.push({ index: squares.length, piece: null })
    } else {
      const color = ch === ch.toUpperCase() ? 'w' : 'b'
      squares.push({ index: squares.length, piece: color + ch.toUpperCase() })
    }
  }
  // 잘못된 FEN이어도 보드 모양은 유지한다
  while (squares.length < 64) squares.push({ index: squares.length, piece: null })
  return squares.slice(0, 64)
}
