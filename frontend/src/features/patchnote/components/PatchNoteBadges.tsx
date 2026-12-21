import type { PatchType } from '../types/patchNote'
import { PATCH_TYPE_LABELS } from '../utils/patchVersion'

/** `v1.2.0` */
export function PatchVersionBadge({ version }: { version: string }) {
  return (
    <span className="rounded-md px-2 py-0.5 font-mono text-[13px] font-bold text-stone-800 ring-1 ring-stone-300 dark:text-stone-100 dark:ring-stone-600">
      v{version}
    </span>
  )
}

const TYPE_CHIP_COLORS: Record<PatchType, string> = {
  MAJOR: 'bg-brand text-white dark:bg-brand-dark dark:text-page-dark',
  MINOR: 'bg-board-light/70 text-board-ink dark:bg-board-dark/25 dark:text-board-light',
  PATCH: 'bg-stone-100 text-stone-600 dark:bg-white/10 dark:text-stone-300',
}

/** 대규모 업데이트 · 업데이트 · 패치 */
export function PatchTypeChip({ type }: { type: PatchType }) {
  return (
    <span className={`rounded-full px-2.5 py-0.5 text-[12px] font-bold ${TYPE_CHIP_COLORS[type]}`}>
      {PATCH_TYPE_LABELS[type]}
    </span>
  )
}

export function LatestChip() {
  return (
    <span className="rounded-full bg-win/10 px-2.5 py-0.5 text-[12px] font-bold text-win dark:bg-win-dark/15 dark:text-win-dark">
      최신
    </span>
  )
}
