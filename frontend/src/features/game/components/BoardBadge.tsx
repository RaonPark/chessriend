import type { CSSProperties } from 'react'
import { Icon } from '@/shared/components/Icon'
import { MOVE_MARKS, type MoveMarkKind } from '../utils/moveSymbols'

/** 퍼즐 판정: good 정답 ✓ / decent 최선은 아니지만 괜찮은 수(점선 ✓) / bad 틀린 수 ✗ */
type PuzzleVerdict = 'good' | 'decent' | 'bad'

export type BoardBadgeKind = MoveMarkKind | PuzzleVerdict

interface BoardBadgeProps {
  kind: BoardBadgeKind
  /** 도착 칸 ("f6") */
  square: string
  orientation: 'white' | 'black'
  /** 나타나는 움직임 등 (오픈페이지 예시) */
  className?: string
  style?: CSSProperties
}

const VERDICTS: Record<PuzzleVerdict, { label: string; icon: 'check' | 'x'; tone: string }> = {
  good: { label: '정답', icon: 'check', tone: 'text-win' },
  decent: { label: '괜찮은 수', icon: 'check', tone: 'text-win' },
  bad: { label: '오답', icon: 'x', tone: 'text-loss' },
}

/** 기호마다 24×24 안에서의 글자 크기와 자간 — 한 글자와 두 글자의 무게가 비슷해 보이게 */
const GLYPH_SIZE: Record<MoveMarkKind, { fontSize: number; letterSpacing: number }> = {
  brilliant: { fontSize: 15, letterSpacing: 0.6 },
  only: { fontSize: 16, letterSpacing: 0 },
  blunder: { fontSize: 13, letterSpacing: -0.6 },
  mistake: { fontSize: 16, letterSpacing: 0 },
  inaccuracy: { fontSize: 14, letterSpacing: -0.2 },
  interesting: { fontSize: 14, letterSpacing: -0.2 },
}

const SOLID = 'shadow-[inset_0_0_0_max(1.5px,8.5cqw)_currentColor,0_2px_5px_rgba(0,0,0,0.4)]'
const DASHED = 'border-2 border-dashed border-current shadow-[0_2px_5px_rgba(0,0,0,0.4)]'

/**
 * 보드 배지 — 도착 칸의 오른쪽 위 모서리에 걸치는 크림색 딱지. 복기·퍼즐·오픈페이지 보드가 함께 쓴다.
 * 보드와 크기가 같은 `relative` 상자 안에 둔다. 폭은 칸의 44%(보드의 5.5%)이고, 보드 조작을 막지 않는다.
 */
export function BoardBadge({ kind, square, orientation, className = '', style }: BoardBadgeProps) {
  const file = square.charCodeAt(0) - 97 // a = 0
  const rank = Number(square[1]) // 1~8
  const col = orientation === 'white' ? file : 7 - file
  const row = orientation === 'white' ? 8 - rank : rank - 1

  const verdict = isVerdict(kind) ? VERDICTS[kind] : null
  const mark = isVerdict(kind) ? null : MOVE_MARKS[kind]
  return (
    <span
      data-testid="move-feedback"
      data-square={square}
      role="img"
      aria-label={mark ? `${mark.koLabel} (${mark.symbol})` : verdict?.label}
      className={`pointer-events-none absolute z-10 aspect-square w-[5.5%] -translate-x-[62%] -translate-y-[38%] [container-type:inline-size] ${className}`}
      style={{ left: `${(col + 1) * 12.5}%`, top: `${row * 12.5}%`, ...style }}
    >
      <span
        className={`flex h-full w-full items-center justify-center rounded-[30%] bg-mark-paper ${kind === 'decent' ? DASHED : SOLID} ${
          mark?.lightClassName ?? verdict?.tone
        }`}
      >
        {isVerdict(kind) ? <Icon name={VERDICTS[kind].icon} className="h-[70%] w-[70%] stroke-[3.5]" /> : <Glyph kind={kind} />}
      </span>
    </span>
  )
}

function isVerdict(kind: BoardBadgeKind): kind is PuzzleVerdict {
  return kind in VERDICTS
}

/** 기보 기호 — 배지 크기에 맞춰 커지도록 SVG 글자로 */
function Glyph({ kind }: { kind: MoveMarkKind }) {
  const { fontSize, letterSpacing } = GLYPH_SIZE[kind]
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className="h-full w-full">
      <text
        x={12 + letterSpacing / 2} // 마지막 글자 뒤에도 붙는 자간만큼 가운데를 맞춘다
        y={(12 + fontSize * 0.365).toFixed(1)}
        textAnchor="middle"
        fontSize={fontSize}
        fontWeight={800}
        letterSpacing={letterSpacing}
        fill="currentColor"
      >
        {MOVE_MARKS[kind].symbol}
      </text>
    </svg>
  )
}
