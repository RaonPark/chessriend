import { useState } from 'react'
import { Icon } from '@/shared/components/Icon'
import { Switch } from '@/shared/components/Switch'
import { NAV_ITEM_ACTIVE, NAV_ITEM_IDLE } from '@/shared/styles/navStyles'
import { PUZZLE_THEMES } from '../utils/puzzleThemes'
import type { PuzzleTheme, PuzzleThemeCount, PuzzleThemeCountsResponse } from '../types/puzzle'

interface PuzzleThemeLnbProps {
  /** 불러오는 중이거나 실패했으면 undefined — 「모든 퍼즐」만 둔다 */
  counts: PuzzleThemeCountsResponse | undefined
  selected: PuzzleTheme | null
  onSelect: (theme: PuzzleTheme | null) => void
  includeSolved: boolean
  onIncludeSolvedChange: (value: boolean) => void
}

/**
 * 퍼즐 왼쪽 메뉴 (시안 C) — 게임 목록의 「모든 게임 / 내 폴더 / 오프닝별」과 같은 자리.
 * 남은 퍼즐이 많은 테마부터, 다 푼 테마는 「완료한 테마」로 접는다. 퍼즐이 없는 테마는 숨긴다
 */
export function PuzzleThemeLnb({ counts, selected, onSelect, includeSolved, onIncludeSolvedChange }: PuzzleThemeLnbProps) {
  const [doneOpen, setDoneOpen] = useState(false)
  const themes = counts?.themes.filter((t) => t.count > 0) ?? []
  const open = themes.filter((t) => t.remaining > 0).sort((a, b) => b.remaining - a.remaining || b.count - a.count)
  const done = themes.filter((t) => t.remaining === 0).sort((a, b) => b.count - a.count)
  // 고른 테마가 완료한 테마에 있거나 모두 풀었으면 펼쳐 둔다
  const forceDoneOpen = open.length === 0 || done.some((t) => t.theme === selected)

  return (
    <nav aria-label="퍼즐 분류" className="space-y-5">
      <button
        type="button"
        aria-current={selected === null ? 'true' : undefined}
        onClick={() => onSelect(null)}
        className={`flex w-full items-center gap-2 rounded-md px-3 py-2 text-left text-[14px] transition ${selected === null ? NAV_ITEM_ACTIVE : NAV_ITEM_IDLE}`}
      >
        <Icon name="list" />
        <span className="flex-1">모든 퍼즐</span>
        {counts && <span className="text-[12px] font-normal tabular-nums text-stone-500 dark:text-stone-400">{counts.remainingCount}</span>}
      </button>

      {counts && counts.totalCount > 0 && (
        <>
          <div>
            <p className="mb-1 flex items-baseline justify-between px-3 text-[12px] font-bold text-stone-400 dark:text-stone-500">
              <span>테마별</span>
              <span className="font-normal">남은 퍼즐</span>
            </p>
            {open.map((t) => (
              <ThemeItem key={t.theme} count={t} active={selected === t.theme} onSelect={onSelect} />
            ))}
            {done.length > 0 && (
              <details
                open={doneOpen || forceDoneOpen}
                onToggle={(e) => setDoneOpen(e.currentTarget.open)}
                className="group mt-2"
              >
                <summary
                  className={`flex cursor-pointer list-none items-center gap-1.5 rounded-md px-3 py-2 text-[13px] font-semibold [&::-webkit-details-marker]:hidden ${NAV_ITEM_IDLE}`}
                >
                  <Icon name="chevronRight" className="h-3.5 w-3.5 transition group-open:rotate-90" />
                  완료한 테마
                  <span className="ml-auto text-[12px] font-normal tabular-nums text-stone-500 dark:text-stone-400">{done.length}</span>
                </summary>
                {done.map((t) => (
                  <ThemeItem key={t.theme} count={t} active={selected === t.theme} onSelect={onSelect} />
                ))}
              </details>
            )}
          </div>

          <div className="border-t border-stone-200 pt-4 dark:border-stone-800">
            <Switch checked={includeSolved} onChange={onIncludeSolvedChange} label="푼 퍼즐 포함" className="w-full px-3 py-1.5" />
          </div>
        </>
      )}
    </nav>
  )
}

function ThemeItem({ count, active, onSelect }: { count: PuzzleThemeCount; active: boolean; onSelect: (theme: PuzzleTheme) => void }) {
  const { label, description } = PUZZLE_THEMES[count.theme]
  return (
    <button
      type="button"
      title={description}
      aria-current={active ? 'true' : undefined}
      onClick={() => onSelect(count.theme)}
      className={`flex w-full items-center gap-2 rounded-md px-3 py-1.5 text-left text-[14px] transition ${active ? NAV_ITEM_ACTIVE : NAV_ITEM_IDLE}`}
    >
      <span className="min-w-0 flex-1 truncate">{label}</span>
      {count.remaining > 0 ? (
        <span className="text-[12px] font-normal tabular-nums text-stone-500 dark:text-stone-400">{count.remaining}</span>
      ) : (
        <span title="모두 풀었습니다" className="text-win dark:text-win-dark">
          <Icon name="check" className="h-3.5 w-3.5" />
          <span className="sr-only">모두 풀었습니다</span>
        </span>
      )}
    </button>
  )
}
