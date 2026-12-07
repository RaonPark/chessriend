import { useEffect, useRef } from 'react'
import { MOVE_SYMBOLS } from '@/features/game/utils/moveSymbols'
import type { TimelinePly } from '../utils/puzzleTimeline'

interface PuzzleMoveListProps {
  timeline: TimelinePly[]
  /** 상대 실수 분류 — 실수 칸에 기보 기호(? / ??) */
  opponentClassification: 'mistake' | 'blunder'
  /** 보드에 보이는 칸 (강조) */
  currentPly: number | null
  /** 수를 눌러 그 포지션 보기 — 풀고 난 뒤에만 (없으면 표시만) */
  onSelect?: (ply: number) => void
  /** 바깥 패널에 맞춘 크기 제한 등 */
  className?: string
}

/**
 * 퍼즐 기보 — 게임 첫 수부터 상대의 실수까지 + 퍼즐에서 둔 수.
 * 2열(백/흑) 기보. 상대의 실수는 기보 기호로, 퍼즐에서 둔 수는 amber 로 구분한다.
 * 테두리 없이 퍼즐 패널 안에서 남는 높이를 채우고, 넘치면 스크롤한다.
 */
export function PuzzleMoveList({ timeline, opponentClassification, currentPly, onSelect, className = '' }: PuzzleMoveListProps) {
  const containerRef = useRef<HTMLDivElement>(null)

  // 새 수가 붙거나 보는 칸이 바뀌면 그 칸이 보이게 (처음엔 맨 아래 = 퍼즐 순간).
  // 패널 아래에 실패/결과 블록이 붙어 기보 영역이 줄어들 때도 다시 맞춘다
  useEffect(() => {
    const container = containerRef.current
    if (!container) return
    // 기보 상자 안에서만 스크롤한다 (scrollIntoView 는 좁은 화면에서 페이지까지 끌고 내려간다)
    const reveal = () => {
      const active = container.querySelector<HTMLElement>('[data-current="true"]')
      if (!active) {
        container.scrollTop = container.scrollHeight
        return
      }
      const box = container.getBoundingClientRect()
      const item = active.getBoundingClientRect()
      if (item.top < box.top) container.scrollTop -= box.top - item.top
      else if (item.bottom > box.bottom) container.scrollTop += item.bottom - box.bottom
    }
    reveal()
    if (typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(reveal)
    observer.observe(container)
    return () => observer.disconnect()
  }, [timeline.length, currentPly])

  if (timeline.length === 0) return null

  const rows = groupRows(timeline)
  const symbol = MOVE_SYMBOLS[opponentClassification]

  return (
    <div
      ref={containerRef}
      aria-label="기보"
      className={`min-h-0 flex-1 overflow-y-auto text-sm ${className}`}
    >
      <ol className="divide-y divide-amber-50 dark:divide-gray-700/60">
        {rows.map(({ number, white, black }) => (
          <li key={number} className="grid grid-cols-[2.5rem_1fr_1fr] items-center">
            <span className="px-2 py-1 text-right text-xs tabular-nums text-amber-600/70 dark:text-gray-500">{number}.</span>
            <MoveCell ply={white} symbol={symbol} currentPly={currentPly} onSelect={onSelect} />
            <MoveCell ply={black} symbol={symbol} currentPly={currentPly} onSelect={onSelect} />
          </li>
        ))}
      </ol>
    </div>
  )
}

interface MoveCellProps {
  ply: TimelinePly | undefined
  symbol: { symbol: string; className: string }
  currentPly: number | null
  onSelect?: (ply: number) => void
}

function MoveCell({ ply, symbol, currentPly, onSelect }: MoveCellProps) {
  if (!ply) return <span className="px-2 py-1 text-gray-300 dark:text-gray-600">…</span>

  const isCurrent = ply.ply === currentPly
  const canSelect = onSelect != null && ply.fen != null
  const tone =
    ply.kind === 'puzzle'
      ? 'font-semibold text-amber-800 dark:text-amber-300'
      : ply.kind === 'mistake'
        ? 'font-semibold text-gray-900 dark:text-gray-100'
        : 'text-gray-700 dark:text-gray-300'
  const className = `flex w-full items-center gap-0.5 px-2 py-1 text-left ${tone} ${
    isCurrent ? 'bg-amber-100 dark:bg-amber-900/40' : ''
  } ${
    canSelect
      ? 'cursor-pointer outline-none transition hover:bg-amber-50 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-amber-400 dark:hover:bg-gray-700'
      : ''
  }`

  const content = (
    <>
      {ply.san}
      {ply.kind === 'mistake' && <span className={`font-bold ${symbol.className}`}>{symbol.symbol}</span>}
    </>
  )

  return canSelect ? (
    <button type="button" data-current={isCurrent} onClick={() => onSelect(ply.ply)} className={className}>
      {content}
    </button>
  ) : (
    <span data-current={isCurrent} className={className}>
      {content}
    </span>
  )
}

/** ply 목록 → 수번별 (백, 흑) 행 */
function groupRows(timeline: TimelinePly[]): { number: number; white?: TimelinePly; black?: TimelinePly }[] {
  const rows = new Map<number, { number: number; white?: TimelinePly; black?: TimelinePly }>()
  for (const ply of timeline) {
    const number = Math.floor(ply.ply / 2) + 1
    const row = rows.get(number) ?? { number }
    if (ply.ply % 2 === 0) row.white = ply
    else row.black = ply
    rows.set(number, row)
  }
  return [...rows.values()]
}
