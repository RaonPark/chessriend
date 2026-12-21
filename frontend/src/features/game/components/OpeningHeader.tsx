import { useOpeningSummary } from '../api/queries'
import { CpMeter, ResultMark } from './GameBadges'
import { MiniBoard } from './MiniBoard'
import { OUTCOME_BAR, OUTCOME_LABELS } from '../utils/gameDisplay'
import { formatMoveSequence } from '../utils/moveNumber'
import { openingFilterOf, type LnbSelection } from '../utils/gameFilters'
import type { OwnerOutcome } from '../utils/outcome'

/**
 * LNB에서 오프닝을 고르면 목록 위에 나오는 머리판: 대표 장면·수순, 승/무/패와 비율 막대, 내 cp loss 평균.
 * 목록의 결과·시간·분석 필터와 상관없이 그 오프닝 전체로 센다 (2026-12-18 결정)
 */
export function OpeningHeader({ selection }: { selection: Extract<LnbSelection, { type: 'opening' }> }) {
  const { data: summary, isError } = useOpeningSummary(openingFilterOf(selection))

  // 머리판은 덧붙이는 정보라 실패하면 조용히 접는다 (목록은 따로 보인다)
  if (isError) return null
  if (!summary) return <div aria-hidden className="h-[168px] border-b border-stone-200 dark:border-stone-800" />

  const counts: [OwnerOutcome, number][] = [
    ['win', summary.wins],
    ['draw', summary.draws],
    ['loss', summary.losses],
  ]
  const recordLabel = counts.map(([outcome, n]) => `${OUTCOME_LABELS[outcome]} ${n}`).join(', ')

  return (
    <section aria-label="오프닝 전적" className="flex items-center gap-7 border-b border-stone-200 p-6 dark:border-stone-800">
      {summary.line && (
        <div className="w-[120px] shrink-0">
          <MiniBoard fen={summary.line.fen} className="rounded-[3px] shadow-sm ring-1 ring-black/5" />
        </div>
      )}
      <div className="min-w-0 flex-1">
        {summary.line && (
          <p className="text-[15px] font-bold tabular-nums text-stone-800 dark:text-stone-100">{formatMoveSequence(summary.line.moves)}</p>
        )}
        <div className="mt-3 flex items-center gap-5">
          {counts.map(([outcome, n]) => (
            <span key={outcome} className="inline-flex items-center gap-1.5">
              <ResultMark outcome={outcome} />
              <span className="sr-only">{OUTCOME_LABELS[outcome]}</span>
              <b className="text-[16px] tabular-nums text-stone-900 dark:text-stone-50">{n}</b>
            </span>
          ))}
        </div>
        <div role="img" aria-label={recordLabel} className="mt-2.5 flex h-2 w-full max-w-[360px] gap-[2px]">
          {summary.wins + summary.draws + summary.losses === 0 && <span className="h-full flex-1 rounded-full bg-stone-200 dark:bg-stone-700" />}
          {counts.map(([outcome, n]) =>
            n > 0 ? (
              <span key={outcome} title={`${OUTCOME_LABELS[outcome]} ${n}`} className={`h-full rounded-full ${OUTCOME_BAR[outcome]}`} style={{ flex: n }} />
            ) : null,
          )}
        </div>
        <div className="mt-3.5 flex max-w-[360px] items-center gap-3">
          <span className="shrink-0 text-[11px] font-bold text-stone-400">cp loss 평균</span>
          <CpMeter cp={summary.avgAcpl} row width="flex-1" />
        </div>
      </div>
    </section>
  )
}
