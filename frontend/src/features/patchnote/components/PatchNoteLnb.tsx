import { NAV_ITEM_ACTIVE, NAV_ITEM_IDLE } from '@/shared/styles/navStyles'
import type { PatchNoteSummary } from '../types/patchNote'
import { formatPatchDateShort, groupByMinor } from '../utils/patchVersion'

interface PatchNoteLnbProps {
  /** 최신 버전부터 */
  notes: PatchNoteSummary[]
  selectedVersion: string
  onSelect: (version: string) => void
}

const DIGIT = 'font-bold text-brand dark:text-brand-dark'

/** 패치 노트 왼쪽 버전 목록 — v1.2 · v1.1처럼 앞 두 자리로 묶는다. 게임 목록 왼쪽 메뉴와 같은 모양 */
export function PatchNoteLnb({ notes, selectedVersion, onSelect }: PatchNoteLnbProps) {
  return (
    <nav aria-label="버전 목록" className="space-y-4">
      {groupByMinor(notes).map(({ group, notes: groupNotes }) => (
        <div key={group}>
          <p className="mb-1 px-3 text-[12px] font-bold text-stone-400 dark:text-stone-500">v{group}</p>
          {groupNotes.map((note) => {
            const active = note.version === selectedVersion
            return (
              <button
                key={note.version}
                type="button"
                onClick={() => onSelect(note.version)}
                aria-current={active ? 'true' : undefined}
                className={`block w-full rounded-md px-3 py-1.5 text-left transition ${active ? NAV_ITEM_ACTIVE : NAV_ITEM_IDLE}`}
              >
                <span className="flex items-baseline justify-between gap-2">
                  <span className="font-mono text-[13px] font-semibold">v{note.version}</span>
                  <span className="text-[11px] font-normal tabular-nums text-stone-400 dark:text-stone-500">
                    {formatPatchDateShort(note.date)}
                  </span>
                </span>
                <span
                  className={`mt-0.5 block truncate text-[12px] font-normal ${active ? '' : 'text-stone-500 dark:text-stone-400'}`}
                >
                  {note.title}
                </span>
              </button>
            )
          })}
        </div>
      ))}

      <div className="border-t border-stone-200 px-3 pt-4 text-[12px] text-stone-500 dark:border-stone-800 dark:text-stone-400">
        <p className="mb-2 font-bold text-stone-400 dark:text-stone-500">버전 읽는 법</p>
        <p className="font-mono">
          <span className={DIGIT}>1</span>.2.1 <span className="font-sans">— 대규모 업데이트</span>
        </p>
        <p className="mt-1 font-mono">
          1.<span className={DIGIT}>2</span>.1 <span className="font-sans">— 새 기능 업데이트</span>
        </p>
        <p className="mt-1 font-mono">
          1.2.<span className={DIGIT}>1</span> <span className="font-sans">— 패치(수정·조정)</span>
        </p>
      </div>
    </nav>
  )
}

/** 목록을 불러오는 동안 자리만 */
export function PatchNoteLnbSkeleton() {
  return (
    <div aria-hidden className="space-y-4 px-3">
      {[0, 1, 2, 3].map((i) => (
        <div key={i} className="space-y-1.5">
          <div className="h-3.5 w-20 animate-pulse rounded bg-stone-200 dark:bg-white/[0.08]" />
          <div className="h-3 w-36 animate-pulse rounded bg-stone-100 dark:bg-white/[0.05]" />
        </div>
      ))}
    </div>
  )
}
