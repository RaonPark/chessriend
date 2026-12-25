import type { ReactNode } from 'react'
import { Icon } from '@/shared/components/Icon'
import { Switch } from '@/shared/components/Switch'
import { NAV_ITEM_ACTIVE, NAV_ITEM_IDLE } from '@/shared/styles/navStyles'
import { GAME_PHASE_LABELS, isSameMistakeFilter, MISTAKE_CLASSIFICATION_LABELS } from '../utils/mistakeFilters'
import type { MistakeCountsResponse, MistakeFilter } from '../types/puzzle'

interface PuzzleMistakeLnbProps {
  /** 불러오는 중이거나 실패했으면 undefined — 「모든 실수」만 둔다 */
  counts: MistakeCountsResponse | undefined
  selected: MistakeFilter
  onSelect: (filter: MistakeFilter) => void
  includeSolved: boolean
  onIncludeSolvedChange: (value: boolean) => void
}

/**
 * 내 실수 퍼즐 왼쪽 메뉴 (시안 A안) — 「모든 실수」, 종류별(블런더·실수), 장면별(오프닝·미들게임·엔드게임), 「푼 퍼즐 포함」.
 * 한 번에 하나만 고른다. 숫자는 남은 퍼즐, 다 풀었으면 ✓. 퍼즐이 없는 항목은 숨긴다
 */
export function PuzzleMistakeLnb({ counts, selected, onSelect, includeSolved, onIncludeSolvedChange }: PuzzleMistakeLnbProps) {
  const classifications = counts?.classifications.filter((c) => c.count > 0) ?? []
  const phases = counts?.phases.filter((p) => p.count > 0) ?? []

  return (
    <nav aria-label="퍼즐 분류" className="space-y-5">
      <FilterItem
        label="모든 실수"
        icon={<Icon name="list" />}
        count={counts?.totalCount}
        remaining={counts?.remainingCount}
        active={selected === null}
        onClick={() => onSelect(null)}
        large
      />

      {counts && counts.totalCount > 0 && (
        <>
          <div>
            <GroupTitle>종류별</GroupTitle>
            {classifications.map((c) => {
              const { label, symbol, className } = MISTAKE_CLASSIFICATION_LABELS[c.classification]
              const filter = { classification: c.classification }
              return (
                <FilterItem
                  key={c.classification}
                  label={label}
                  symbol={
                    <i aria-hidden className={`ml-1 text-[14px] font-[850] tracking-[-0.04em] ${className}`}>
                      {symbol}
                    </i>
                  }
                  count={c.count}
                  remaining={c.remaining}
                  active={isSameMistakeFilter(selected, filter)}
                  onClick={() => onSelect(filter)}
                />
              )
            })}
          </div>

          <div>
            <GroupTitle>장면별</GroupTitle>
            {phases.map((p) => {
              const filter = { phase: p.phase }
              return (
                <FilterItem
                  key={p.phase}
                  label={GAME_PHASE_LABELS[p.phase]}
                  count={p.count}
                  remaining={p.remaining}
                  active={isSameMistakeFilter(selected, filter)}
                  onClick={() => onSelect(filter)}
                />
              )
            })}
          </div>

          <div className="border-t border-stone-200 pt-4 dark:border-stone-800">
            <Switch checked={includeSolved} onChange={onIncludeSolvedChange} label="푼 퍼즐 포함" className="w-full px-3 py-1.5" />
          </div>
        </>
      )}
    </nav>
  )
}

function GroupTitle({ children }: { children: ReactNode }) {
  return (
    <p className="mb-1 flex items-baseline justify-between px-3 text-[12px] font-bold text-stone-400 dark:text-stone-500">
      <span>{children}</span>
      <span className="font-normal">남은 퍼즐</span>
    </p>
  )
}

interface FilterItemProps {
  label: string
  icon?: ReactNode
  /** 이름 뒤 기보 기호 (? / ??) */
  symbol?: ReactNode
  /** 수를 아직 못 받았으면 undefined — 숫자를 비운다 */
  count: number | undefined
  remaining: number | undefined
  active: boolean
  onClick: () => void
  /** 「모든 실수」 — 갈래 항목보다 조금 높다 */
  large?: boolean
}

function FilterItem({ label, icon, symbol, count, remaining, active, onClick, large = false }: FilterItemProps) {
  return (
    <button
      type="button"
      aria-current={active ? 'true' : undefined}
      onClick={onClick}
      className={`flex w-full items-center gap-2 rounded-md px-3 text-left text-[14px] transition ${large ? 'py-2' : 'py-1.5'} ${
        active ? NAV_ITEM_ACTIVE : NAV_ITEM_IDLE
      }`}
    >
      {icon}
      <span className="min-w-0 flex-1 truncate">
        {label}
        {symbol}
      </span>
      {count != null && remaining != null && (
        remaining === 0 && count > 0 ? (
          <span title="모두 풀었습니다" className="text-win dark:text-win-dark">
            <Icon name="check" className="h-3.5 w-3.5" />
            <span className="sr-only">모두 풀었습니다</span>
          </span>
        ) : (
          <span className="text-[12px] font-normal tabular-nums text-stone-500 dark:text-stone-400">{remaining}</span>
        )
      )}
    </button>
  )
}
