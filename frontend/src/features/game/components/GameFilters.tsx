import { useEffect, useRef, useState } from 'react'
import { Icon } from '@/shared/components/Icon'
import { ICON_BTN } from '@/shared/styles/buttonStyles'
import { Switch } from '@/shared/components/Switch'
import { ResultMark } from './GameBadges'
import { TimeModeIcon } from './TimeCategoryIcon'
import { TIME_CATEGORY_LABELS } from '../utils/timeCategory'
import { OUTCOME_LABELS } from '../utils/gameDisplay'
import { TIME_MODES, hasActiveFilters, type GameFilterValue, type TimeMode } from '../utils/gameFilters'
import type { OwnerOutcome } from '../utils/outcome'
import type { GameOutcomeFilter, GameSource, RatingBand } from '../types/game'

const OUTCOMES: { value: GameOutcomeFilter; outcome: OwnerOutcome }[] = [
  { value: 'WIN', outcome: 'win' },
  { value: 'LOSS', outcome: 'loss' },
  { value: 'DRAW', outcome: 'draw' },
]

const SOURCES: { value: GameSource; label: string }[] = [
  { value: 'LICHESS', label: 'Lichess' },
  { value: 'CHESS_COM', label: 'Chess.com' },
]

const RATING_BANDS: { value: RatingBand; label: string }[] = [
  { value: 'UNDER_1200', label: '~1199' },
  { value: 'FROM_1200_TO_1499', label: '1200–1499' },
  { value: 'FROM_1500_TO_1799', label: '1500–1799' },
  { value: 'FROM_1800_TO_2099', label: '1800–2099' },
  { value: 'FROM_2100', label: '2100+' },
  { value: 'UNRATED', label: '레이팅 없음' },
]

interface GameFiltersProps {
  value: GameFilterValue
  onChange: (next: GameFilterValue) => void
  onReset: () => void
  /** "선택"을 누르면 게임을 고르는 줄로 바뀐다 */
  onStartSelecting: () => void
}

/**
 * 목록 위 필터 줄: 결과 · 시간(그림 버튼, 여러 개) · 플랫폼·상대 레이팅(펼침) · 분석한 게임만 · 초기화 · 선택.
 * 자주 쓰는 결과·시간은 늘 보이고, 드문 플랫폼·레이팅은 슬라이더 버튼 뒤에 둔다
 */
export function GameFilters({ value, onChange, onReset, onStartSelecting }: GameFiltersProps) {
  const set = (patch: Partial<GameFilterValue>) => onChange({ ...value, ...patch })
  const timeModes = value.timeModes ?? []

  function toggleTime(mode: TimeMode) {
    set({ timeModes: timeModes.includes(mode) ? timeModes.filter((m) => m !== mode) : [...timeModes, mode] })
  }

  return (
    <div className="flex flex-wrap items-center gap-3 border-b border-stone-200 px-6 py-2.5 dark:border-stone-800">
      <div role="radiogroup" aria-label="결과" className="flex rounded-md bg-stone-100 p-0.5 text-[13px] dark:bg-white/[0.06]">
        <SegmentRadio checked={!value.outcome} label="전체" onSelect={() => set({ outcome: undefined })}>
          <span className={`font-semibold ${!value.outcome ? 'text-stone-900 dark:text-white' : 'text-stone-600 dark:text-stone-300'}`}>전체</span>
        </SegmentRadio>
        {OUTCOMES.map(({ value: outcomeValue, outcome }) => (
          <SegmentRadio
            key={outcomeValue}
            checked={value.outcome === outcomeValue}
            label={OUTCOME_LABELS[outcome]}
            onSelect={() => set({ outcome: outcomeValue })}
          >
            <ResultMark outcome={outcome} />
          </SegmentRadio>
        ))}
      </div>

      <div role="group" aria-label="시간" className="flex rounded-md bg-stone-100 p-0.5 dark:bg-white/[0.06]">
        {TIME_MODES.map((mode) => {
          const on = timeModes.includes(mode)
          return (
            <button
              key={mode}
              type="button"
              aria-pressed={on}
              title={mode === 'BULLET' ? '불릿 (울트라불릿 포함)' : TIME_CATEGORY_LABELS[mode]}
              onClick={() => toggleTime(mode)}
              className={`inline-flex h-9 w-11 items-center justify-center rounded-lg transition ${
                on ? 'bg-white shadow-sm ring-2 ring-board-dark dark:bg-stone-700' : 'hover:bg-black/5 dark:hover:bg-white/10'
              }`}
            >
              <TimeModeIcon mode={mode} size={28} />
            </button>
          )
        })}
      </div>

      <MoreFilters value={value} onChange={set} />
      <Switch checked={Boolean(value.analyzed)} onChange={(analyzed) => set({ analyzed })} label="분석한 게임만" />

      {hasActiveFilters(value) && (
        <button
          type="button"
          aria-label="필터 초기화"
          title="필터 초기화"
          onClick={onReset}
          className="inline-flex h-9 items-center gap-1.5 rounded-md px-2 text-[13px] font-semibold text-stone-600 hover:bg-stone-100 hover:text-stone-900 dark:text-stone-300 dark:hover:bg-white/[0.06] dark:hover:text-white"
        >
          <Icon name="reset" />
          초기화
        </button>
      )}
      <button
        type="button"
        onClick={onStartSelecting}
        className="ml-auto text-[13px] font-semibold text-stone-700 hover:text-stone-950 dark:text-stone-300 dark:hover:text-white"
      >
        선택
      </button>
    </div>
  )
}

function SegmentRadio({ checked, label, onSelect, children }: { checked: boolean; label: string; onSelect: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      role="radio"
      aria-checked={checked}
      aria-label={label}
      title={label}
      onClick={onSelect}
      className={`inline-flex h-9 items-center justify-center rounded-lg px-2.5 ${
        checked ? 'bg-white shadow-sm dark:bg-stone-700' : 'hover:bg-black/5 dark:hover:bg-white/10'
      }`}
    >
      {children}
    </button>
  )
}

/** 슬라이더 버튼 → 플랫폼·상대 레이팅 펼침. 둘 중 하나라도 걸려 있으면 버튼에 점 */
function MoreFilters({ value, onChange }: { value: GameFilterValue; onChange: (patch: Partial<GameFilterValue>) => void }) {
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)
  const active = Boolean(value.source || value.ratingBand)

  useEffect(() => {
    if (!open) return
    function handlePointerDown(e: MouseEvent) {
      if (!ref.current?.contains(e.target as Node)) setOpen(false)
    }
    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('mousedown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [open])

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        aria-label="플랫폼·상대 레이팅"
        title="플랫폼·상대 레이팅"
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
        className={`relative ${ICON_BTN} ${open ? 'bg-stone-200/60 text-stone-900 dark:bg-white/[0.06] dark:text-white' : ''}`}
      >
        <Icon name="sliders" />
        {active && <span aria-hidden className="absolute right-1 top-1 h-1.5 w-1.5 rounded-full bg-brand dark:bg-brand-dark" />}
      </button>
      {open && (
        <div className="absolute left-0 top-full z-20 mt-1.5 w-[300px] space-y-4 rounded-lg bg-white p-4 shadow-lg ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-700">
          <PillGroup label="플랫폼" options={SOURCES} selected={value.source} onSelect={(source) => onChange({ source })} />
          <PillGroup label="상대 레이팅" options={RATING_BANDS} selected={value.ratingBand} onSelect={(ratingBand) => onChange({ ratingBand })} />
        </div>
      )}
    </div>
  )
}

function PillGroup<T extends string>({ label, options, selected, onSelect }: {
  label: string
  options: { value: T; label: string }[]
  selected: T | undefined
  onSelect: (value: T | undefined) => void
}) {
  const all: { value: T | undefined; label: string }[] = [{ value: undefined, label: '전체' }, ...options]
  return (
    <div>
      <p className="mb-1.5 text-[12px] font-bold text-stone-500 dark:text-stone-400">{label}</p>
      <div role="radiogroup" aria-label={label} className="flex flex-wrap gap-1.5">
        {all.map((option) => {
          const checked = selected === option.value
          return (
            <button
              key={option.label}
              type="button"
              role="radio"
              aria-checked={checked}
              onClick={() => onSelect(option.value)}
              className={`whitespace-nowrap rounded-md px-2.5 py-1 text-[13px] transition ${
                checked
                  ? 'bg-board-light/60 font-semibold text-board-ink dark:bg-board-dark/25 dark:text-board-light'
                  : 'text-stone-700 hover:bg-stone-100 dark:text-stone-300 dark:hover:bg-white/[0.06]'
              }`}
            >
              {option.label}
            </button>
          )
        })}
      </div>
    </div>
  )
}
