import type { PatchNoteSummary } from '../types/patchNote'
import { formatPatchDateShort, groupByMinor } from '../utils/patchVersion'

interface PatchNoteLnbProps {
  /** 최신 버전부터 */
  notes: PatchNoteSummary[]
  selectedVersion: string
  onSelect: (version: string) => void
}

const ITEM = 'block w-full rounded-lg px-2.5 py-1.5 text-left transition'
const ACTIVE = 'bg-amber-100 text-amber-900 dark:bg-gray-700 dark:text-amber-200'
const IDLE = 'text-gray-700 hover:bg-amber-50 dark:text-gray-300 dark:hover:bg-gray-700/60'
const DIGIT = 'font-mono font-bold text-amber-800 dark:text-amber-300'

/** 패치 노트 왼쪽 버전 목록 — v1.2 · v1.1처럼 앞 두 자리로 묶는다 */
export function PatchNoteLnb({ notes, selectedVersion, onSelect }: PatchNoteLnbProps) {
  return (
    <nav
      aria-label="버전 목록"
      className="w-full shrink-0 md:w-56 space-y-0.5 rounded-xl border border-amber-200 bg-white p-3 dark:border-gray-700 dark:bg-gray-800"
    >
      {groupByMinor(notes).map(({ group, notes: groupNotes }, i) => (
        <div key={group} className="space-y-0.5">
          <div className={`px-2.5 pb-1 text-[11px] font-bold text-amber-600 dark:text-amber-500 ${i === 0 ? 'pt-1' : 'pt-3'}`}>
            v{group}
          </div>
          {groupNotes.map((note) => {
            const active = note.version === selectedVersion
            return (
              <button
                key={note.version}
                type="button"
                onClick={() => onSelect(note.version)}
                aria-current={active ? 'true' : undefined}
                className={`${ITEM} ${active ? ACTIVE : IDLE}`}
              >
                <span className="flex items-center justify-between gap-2">
                  <span className="font-mono text-[13px] font-semibold">v{note.version}</span>
                  <span className="text-[11px] text-gray-400 dark:text-gray-500">{formatPatchDateShort(note.date)}</span>
                </span>
                <span
                  className={`mt-0.5 block truncate text-xs ${active ? 'text-amber-800 dark:text-amber-300' : 'text-gray-500 dark:text-gray-400'}`}
                >
                  {note.title}
                </span>
              </button>
            )
          })}
        </div>
      ))}

      <div className="mt-3 border-t border-amber-100 px-2.5 pt-3 text-[11px] leading-5 text-gray-500 dark:border-gray-700 dark:text-gray-400">
        <p className="mb-1 font-bold text-amber-600 dark:text-amber-500">버전 읽는 법</p>
        <p>
          <span className={DIGIT}>1</span>.2.1 — 대규모 업데이트
        </p>
        <p>
          1.<span className={DIGIT}>2</span>.1 — 새 기능 업데이트
        </p>
        <p>
          1.2.<span className={DIGIT}>1</span> — 패치(수정·조정)
        </p>
      </div>
    </nav>
  )
}

/** 목록을 불러오는 동안 자리만 */
export function PatchNoteLnbSkeleton() {
  return (
    <div
      aria-hidden
      className="w-full shrink-0 md:w-56 rounded-xl border border-amber-200 bg-white p-3 dark:border-gray-700 dark:bg-gray-800"
    >
      {[0, 1, 2, 3].map((i) => (
        <div key={i} className="space-y-1.5 px-2.5 py-2">
          <div className="h-3 w-14 animate-pulse rounded bg-amber-100 dark:bg-gray-700" />
          <div className="h-2.5 w-28 animate-pulse rounded bg-amber-50 dark:bg-gray-700/60" />
        </div>
      ))}
    </div>
  )
}
