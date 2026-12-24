import { PUZZLE_MODE_LABELS } from '../utils/mistakeFilters'
import type { PuzzleMode } from '../types/puzzle'

const MODES: PuzzleMode[] = ['TACTIC', 'MISTAKE']

interface PuzzleModeSegmentProps {
  value: PuzzleMode
  onChange: (mode: PuzzleMode) => void
  /** 자리·보이는 화면 폭 (넓은 화면은 왼쪽 메뉴 위, 좁은 화면은 본문 위) */
  className?: string
}

/**
 * 「전술 | 내 실수」 세그먼트 (시안 A안: docs/mockups/puzzle-mistakes-ui.html) — 왼쪽 메뉴 맨 위.
 * 바탕이 stone-100 이라 DESIGN_SYSTEM 「세그먼트」보다 한 단계 진한 면을 쓴다
 */
export function PuzzleModeSegment({ value, onChange, className = '' }: PuzzleModeSegmentProps) {
  return (
    <div role="group" aria-label="퍼즐 종류" className={`flex gap-1 rounded-md bg-stone-200/80 p-0.5 dark:bg-white/[0.06] ${className}`}>
      {MODES.map((mode) => (
        <button
          key={mode}
          type="button"
          aria-pressed={value === mode}
          onClick={() => onChange(mode)}
          className={`h-8 flex-1 rounded-[5px] text-[13px] transition ${
            value === mode
              ? 'bg-white font-bold text-stone-900 shadow-sm dark:bg-stone-700 dark:text-white'
              : 'text-stone-600 hover:text-stone-900 dark:text-stone-300 dark:hover:text-white'
          }`}
        >
          {PUZZLE_MODE_LABELS[mode]}
        </button>
      ))}
    </div>
  )
}
