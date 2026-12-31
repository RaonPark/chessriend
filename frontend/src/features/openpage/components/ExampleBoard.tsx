import { defaultPieces } from 'react-chessboard'
import { BoardBadge, type BoardBadgeKind } from '@/features/game'
import { at } from '../utils/timing'

const FILES = 'abcdefgh'

interface ExampleBoardProps {
  /** 수를 둔 뒤의 기물 배치 (FEN 첫 부분) */
  placement: string
  /** 방금 둔 수 — 기물이 from에서 to로 움직인다. captured는 to에서 잡힌 기물("bP") */
  move: { from: string; to: string; startAt: number; landAt: number; captured?: string }
  /** 도착 칸 모서리에 붙는 배지 (!!, 정답 ✓) */
  badge: { kind: BoardBadgeKind; startAt: number }
  arrows?: { from: string; to: string; color: string; startAt: number }[]
}

/** 오픈페이지 예시용 보드. 수 하나가 움직이는 그림이라 react-chessboard 본체 대신 칸을 직접 그린다 */
export function ExampleBoard({ placement, move, badge, arrows = [] }: ExampleBoardProps) {
  const pieces = piecesBySquare(placement)
  return (
    <div className="relative grid aspect-square select-none grid-cols-8 overflow-hidden rounded-md shadow-sm">
      {squares().map(({ square, light }) => {
        const piece = pieces.get(square)
        const arriving = square === move.to
        return (
          <span key={square} className={`relative ${light ? 'bg-board-light' : 'bg-board-dark'} ${arriving ? 'z-[3]' : ''}`}>
            {(square === move.from || arriving) && <span className="ex-fade absolute inset-0 bg-amber-500/35" style={at(move.landAt)} />}
            {arriving && move.captured && (
              <span className="ex-captured absolute inset-0" style={at(move.startAt)}>
                {defaultPieces[move.captured]?.()}
              </span>
            )}
            {piece && (
              <span className={`absolute inset-0 ${arriving ? 'ex-slide' : ''}`} style={arriving ? at(move.startAt, slideFrom(move)) : undefined}>
                {defaultPieces[piece]?.()}
              </span>
            )}
          </span>
        )
      })}
      {arrows.length > 0 && (
        <svg viewBox="0 0 8 8" className="absolute inset-0 z-[2] h-full w-full">
          {arrows.map((arrow) => (
            <Arrow key={arrow.from + arrow.to} {...arrow} />
          ))}
        </svg>
      )}
      <BoardBadge kind={badge.kind} square={move.to} orientation="white" className="ex-pop" style={at(badge.startAt)} />
    </div>
  )
}

function Arrow({ from, to, color, startAt }: { from: string; to: string; color: string; startAt: number }) {
  const [x1, y1] = center(from)
  const [x2, y2] = center(to)
  const length = Math.hypot(x2 - x1, y2 - y1)
  const [ux, uy] = [(x2 - x1) / length, (y2 - y1) / length]
  // 화살촉 밑변의 가운데
  const [hx, hy] = [x2 - ux * 0.44, y2 - uy * 0.44]
  const [px, py] = [-uy * 0.25, ux * 0.25]
  return (
    <g className="ex-arrow" style={at(startAt)} fill={color} stroke={color} opacity={0.74}>
      <line pathLength={1} x1={x1 + ux * 0.3} y1={y1 + uy * 0.3} x2={hx} y2={hy} strokeWidth={0.19} />
      <polygon stroke="none" points={`${x2},${y2} ${hx + px},${hy + py} ${hx - px},${hy - py}`} />
    </g>
  )
}

/** 칸 이름 → 왼쪽 위가 (0,0)인 열·행 */
function position(square: string): [number, number] {
  return [FILES.indexOf(square[0]), 8 - Number(square[1])]
}

function center(square: string): [number, number] {
  const [column, row] = position(square)
  return [column + 0.5, row + 0.5]
}

/** 도착 칸에서 본 출발 칸의 거리. 한 칸이 100%다 */
function slideFrom({ from, to }: { from: string; to: string }): Record<string, string> {
  const [fromColumn, fromRow] = position(from)
  const [toColumn, toRow] = position(to)
  return { '--dx': `${(fromColumn - toColumn) * 100}%`, '--dy': `${(fromRow - toRow) * 100}%` }
}

function squares(): { square: string; light: boolean }[] {
  return Array.from({ length: 64 }, (_, i) => {
    const [column, row] = [i % 8, Math.floor(i / 8)]
    return { square: `${FILES[column]}${8 - row}`, light: (column + row) % 2 === 0 }
  })
}

function piecesBySquare(placement: string): Map<string, string> {
  const pieces = new Map<string, string>()
  placement.split('/').forEach((rank, row) => {
    let column = 0
    for (const ch of rank) {
      if (/\d/.test(ch)) {
        column += Number(ch)
        continue
      }
      const color = ch === ch.toUpperCase() ? 'w' : 'b'
      pieces.set(`${FILES[column]}${8 - row}`, color + ch.toUpperCase())
      column++
    }
  })
  return pieces
}
