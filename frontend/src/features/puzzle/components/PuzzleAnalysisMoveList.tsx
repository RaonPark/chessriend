import { useEffect, useRef } from 'react'
import { MOVE_SYMBOLS, formatNumberedMove, type EvalResult } from '@/features/game'
import type { AnalysisCell, AnalysisCursor, AnalysisRow } from '../utils/analysisLine'
import { formatScore } from '../utils/puzzleFormat'
import type { MistakeClassification } from '../types/puzzle'

interface PuzzleAnalysisMoveListProps {
  rows: AnalysisRow[]
  cursor: AnalysisCursor
  /** 시작 직전 상대 수의 기보 기호 — 내 실수 퍼즐은 null (기호 없음) */
  opponentClassification: MistakeClassification | null
  /** 탐색이 끝난 장면의 평가 (없으면 null → … 표시) */
  resultOf: (fen: string) => EvalResult | null
  onSelect: (cursor: AnalysisCursor) => void
}

const sameCursor = (a: AnalysisCursor, b: AnalysisCursor) => a.line === b.line && a.index === b.index

/**
 * 분석 보드 기보 — 퍼즐 수순(상대 실수 + 정답)만 2칸 줄로, 수마다 오른쪽에 평가.
 * 정답 뒤에 이어 둔 수는 남색으로 이어 붙고, 정답 중간에서 갈라진 수순은 그 줄 아래 한 줄(연한 남색 배경)로 둔다.
 */
export function PuzzleAnalysisMoveList({ rows, cursor, opponentClassification, resultOf, onSelect }: PuzzleAnalysisMoveListProps) {
  const containerRef = useRef<HTMLDivElement>(null)
  const symbol = opponentClassification ? MOVE_SYMBOLS[opponentClassification] : null

  // 지금 수가 보이도록 목록 안에서만 스크롤
  useEffect(() => {
    const container = containerRef.current
    const item = container?.querySelector<HTMLElement>('[data-current="true"]')
    if (!container || !item) return
    const box = container.getBoundingClientRect()
    const rect = item.getBoundingClientRect()
    if (rect.top < box.top) container.scrollTop -= box.top - rect.top
    else if (rect.bottom > box.bottom) container.scrollTop += rect.bottom - box.bottom
  }, [cursor, rows])

  const cellProps = (cell: AnalysisCell) => ({
    cell,
    isCurrent: sameCursor(cell.cursor, cursor),
    score: resultOf(cell.fen),
    onSelect,
  })

  return (
    <div ref={containerRef} aria-label="분석 기보" className="min-h-0 flex-1 overflow-y-auto text-sm">
      <ol className="divide-y divide-stone-100 dark:divide-stone-800">
        {rows.map((row) =>
          row.type === 'moves' ? (
            <li key={`m${row.moveNumber}`} className="grid grid-cols-[2.5rem_1fr_1fr] items-center">
              <span className="px-2 py-1 text-right text-xs tabular-nums text-stone-400 dark:text-stone-500">{row.moveNumber}.</span>
              {row.white ? <MoveCell {...cellProps(row.white)} symbol={symbol} /> : <EmptyCell />}
              {row.black ? <MoveCell {...cellProps(row.black)} symbol={symbol} /> : <EmptyCell />}
            </li>
          ) : (
            <li
              key={`v${row.cells[0]?.ply}`}
              aria-label="갈라진 수순"
              className="flex flex-wrap gap-0.5 bg-indigo-50/60 py-1.5 pl-10 pr-2 dark:bg-indigo-950/30"
            >
              {row.cells.map((cell, i) => (
                <VariationCell key={cell.ply} {...cellProps(cell)} numbered={i === 0 || cell.ply % 2 === 0} />
              ))}
            </li>
          ),
        )}
      </ol>
    </div>
  )
}

const TONE: Record<AnalysisCell['kind'], string> = {
  mistake: 'font-semibold text-stone-900 dark:text-stone-100',
  puzzle: 'font-bold text-brand dark:text-brand-dark',
  mine: 'font-medium text-indigo-700 dark:text-indigo-300',
}

interface CellProps {
  cell: AnalysisCell
  isCurrent: boolean
  score: EvalResult | null
  onSelect: (cursor: AnalysisCursor) => void
}

function ScoreText({ score }: { score: EvalResult | null }) {
  return score ? (
    <span className="text-xs tabular-nums text-stone-500 dark:text-stone-400">{formatScore(score)}</span>
  ) : (
    <span className="text-xs text-stone-300 dark:text-stone-600">…</span>
  )
}

function MoveCell({ cell, isCurrent, score, onSelect, symbol }: CellProps & { symbol: { symbol: string; className: string } | null }) {
  const current = cell.kind === 'mine' ? 'bg-indigo-100 dark:bg-indigo-900/40' : 'bg-board-light/60 dark:bg-board-dark/25'
  return (
    <button
      type="button"
      data-current={isCurrent}
      onClick={() => onSelect(cell.cursor)}
      className={`flex w-full items-baseline justify-between gap-2 px-2 py-1 text-left outline-none transition focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-board-dark ${
        isCurrent ? current : 'hover:bg-stone-100 dark:hover:bg-white/[0.06]'
      }`}
    >
      <span className={TONE[cell.kind]}>
        {cell.san}
        {cell.kind === 'mistake' && symbol && <span className={`font-bold ${symbol.className}`}>{symbol.symbol}</span>}
      </span>
      <ScoreText score={score} />
    </button>
  )
}

function VariationCell({ cell, isCurrent, score, onSelect, numbered }: CellProps & { numbered: boolean }) {
  return (
    <button
      type="button"
      data-current={isCurrent}
      onClick={() => onSelect(cell.cursor)}
      className={`inline-flex items-baseline gap-1 rounded px-1 py-0.5 text-indigo-700 outline-none transition focus-visible:ring-2 focus-visible:ring-indigo-400 dark:text-indigo-300 ${
        isCurrent ? 'bg-indigo-100 font-semibold dark:bg-indigo-900/40' : 'hover:bg-indigo-100/70 dark:hover:bg-indigo-900/30'
      }`}
    >
      <span>{numbered ? formatNumberedMove(cell.ply, cell.san) : cell.san}</span>
      <ScoreText score={score} />
    </button>
  )
}

function EmptyCell() {
  return <span className="px-2 py-1 text-stone-300 dark:text-stone-600">…</span>
}
