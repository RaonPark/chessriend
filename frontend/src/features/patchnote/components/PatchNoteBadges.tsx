import type { PatchType } from '../types/patchNote'
import { PATCH_TYPE_LABELS } from '../utils/patchVersion'

/** `v1.2.0` */
export function PatchVersionBadge({ version }: { version: string }) {
  return (
    <span className="rounded-md border border-amber-300 bg-amber-50 px-2 py-0.5 font-mono text-sm font-bold text-amber-800 dark:border-amber-700 dark:bg-gray-900 dark:text-amber-300">
      v{version}
    </span>
  )
}

const TYPE_CHIP_COLORS: Record<PatchType, string> = {
  MAJOR: 'bg-amber-800 text-amber-50 dark:bg-amber-700',
  MINOR: 'bg-amber-100 text-amber-800 dark:bg-amber-900/50 dark:text-amber-300',
  PATCH: 'bg-gray-100 text-gray-600 dark:bg-gray-700 dark:text-gray-300',
}

/** 대규모 업데이트 · 업데이트 · 패치 */
export function PatchTypeChip({ type }: { type: PatchType }) {
  return (
    <span className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${TYPE_CHIP_COLORS[type]}`}>
      {PATCH_TYPE_LABELS[type]}
    </span>
  )
}

export function LatestChip() {
  return (
    <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-medium text-emerald-800 dark:bg-emerald-900/40 dark:text-emerald-300">
      최신
    </span>
  )
}
