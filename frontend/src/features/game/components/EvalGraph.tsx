import type { EvalGraphPoint } from '../utils/evalGraph'
import { MOVE_SYMBOLS } from '../utils/moveSymbols'

interface EvalGraphProps {
  points: EvalGraphPoint[]
  /** 게임의 전체 수(ply) — 가로축 길이 */
  totalMoves: number
  /** 지금 보고 있는 메인라인 수 (-1 = 시작 포지션) */
  currentIndex: number
  /** 그래프를 누른 자리의 수로 이동 */
  onSelect: (moveIndex: number) => void
}

const W = 400
const H = 48

/** 평가 그래프 — 아래 밝은 면이 백의 승률. 블런더·실수 자리에 점, 지금 보는 수에 세로선 */
export function EvalGraph({ points, totalMoves, currentIndex, onSelect }: EvalGraphProps) {
  const last = Math.max(1, totalMoves - 1)
  const xOf = (moveIndex: number) => (moveIndex / last) * 100
  const yOf = (whitePercent: number) => 100 - whitePercent

  const line = points.map((p) => `L${((xOf(p.moveIndex) / 100) * W).toFixed(1)},${((yOf(p.whitePercent) / 100) * H).toFixed(1)}`).join(' ')
  const lastX = points.length > 0 ? ((xOf(points[points.length - 1].moveIndex) / 100) * W).toFixed(1) : '0'
  const area = `M0,${H} L0,${H / 2} ${line} L${lastX},${H} Z`

  function handleClick(e: React.MouseEvent<HTMLButtonElement>) {
    const rect = e.currentTarget.getBoundingClientRect()
    if (rect.width === 0) return
    const ratio = Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width))
    onSelect(Math.round(ratio * (totalMoves - 1)))
  }

  return (
    <button
      type="button"
      onClick={handleClick}
      aria-label="평가 그래프 — 누른 자리의 수로 이동"
      className="relative block h-12 w-full cursor-pointer overflow-hidden rounded-md bg-stone-700 dark:bg-stone-950"
    >
      <svg viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="none" aria-hidden="true" className="absolute inset-0 h-full w-full">
        <path d={area} className="fill-stone-100 dark:fill-stone-300" />
        <line x1="0" y1={H / 2} x2={W} y2={H / 2} stroke="#a8a29e" strokeWidth="1" strokeDasharray="3 3" vectorEffect="non-scaling-stroke" />
      </svg>
      {points
        .filter((p) => p.classification === 'blunder' || p.classification === 'mistake')
        .map((p) => (
          <span
            key={p.moveIndex}
            data-testid="eval-graph-dot"
            title={MOVE_SYMBOLS[p.classification!].koLabel}
            className={`absolute h-[7px] w-[7px] -translate-x-1/2 -translate-y-1/2 rounded-full bg-current ring-1 ring-white/80 ${MOVE_SYMBOLS[p.classification!].lightClassName}`}
            style={{ left: `${xOf(p.moveIndex)}%`, top: `${yOf(p.whitePercent)}%` }}
          />
        ))}
      {currentIndex >= 0 && (
        <span
          data-testid="eval-graph-cursor"
          className="absolute inset-y-0 w-0.5 -translate-x-1/2 bg-amber-500"
          style={{ left: `${xOf(currentIndex)}%` }}
        />
      )}
    </button>
  )
}
