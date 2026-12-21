interface AnalysisProgressProps {
  current: number
  total: number
  onCancel: () => void
}

export function AnalysisProgress({ current, total, onCancel }: AnalysisProgressProps) {
  const percent = total > 0 ? Math.round((current / total) * 100) : 0

  return (
    <div role="status" className="px-3.5 py-3">
      <div className="mb-2 flex items-center justify-between">
        <span className="text-[13px] font-bold text-stone-800 dark:text-stone-100">
          게임 분석 중: {current}/{total} 포지션
        </span>
        <button
          onClick={onCancel}
          className="inline-flex h-7 items-center rounded-md border border-loss/50 px-2.5 text-[12px] font-bold text-loss transition hover:bg-loss/5 dark:border-loss-dark/50 dark:text-loss-dark"
        >
          취소
        </button>
      </div>
      <div className="h-1.5 overflow-hidden rounded-full bg-stone-200 dark:bg-white/10">
        <div
          className="h-full rounded-full bg-win transition-all duration-300 dark:bg-win-dark"
          style={{ width: `${percent}%` }}
        />
      </div>
      <div className="mt-1 text-right text-[11px] tabular-nums text-stone-400 dark:text-stone-500">
        {percent}%
      </div>
    </div>
  )
}
