import type { ReactNode } from 'react'
import { TIME_CATEGORY_LABELS } from '../utils/timeCategory'
import { timeModeOf, type TimeMode } from '../utils/gameFilters'
import type { TimeCategory } from '../types/game'

/**
 * 시간 분류 그림 (24×24, 단색 + 보드 밝은 칸 색 디테일). 시안 `docs/mockups/home-ui.html` ② 빈티지 플랫.
 * 불릿 = 총알, 블리츠 = 번개, 래피드 = 스톱워치, 클래시컬 = 모래시계, 일일 체스 = 해
 */
const MODE_ART: Record<TimeMode, ReactNode> = {
  BULLET: (
    <g transform="rotate(45 12 12)">
      <path d="M8 8V6a4 5 0 0 1 8 0v2Z" />
      <path d="M7.5 9.2h9V20h-9zM7 21h10v2H7z" />
      <path fill="var(--detail)" opacity=".48" d="M9 10h1.5v9H9z" />
    </g>
  ),
  BLITZ: (
    <>
      <path d="M11 1h9l-6 8h7L6 23l4-10H3Z" />
      <path fill="#482200" opacity=".16" d="M10 13h5L6 23Z" />
    </>
  ),
  RAPID: (
    <>
      <path d="M9 1h6v3H9zm8 4 2-2 3 3-2 2Z" />
      <circle cx="12" cy="13.5" r="9.5" />
      <circle cx="12" cy="13.5" r="6.6" fill="var(--detail)" />
      <path d="M12 9v5l4-3" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" fill="none" />
    </>
  ),
  CLASSICAL: (
    <>
      <path d="M4 2h16v3H4zm0 17h16v3H4zM6 6h12q0 3-4 6 4 3 4 6H6q0-3 4-6-4-3-4-6" />
      <path fill="var(--detail)" d="M9 8h6l-3 3zm0 9 3-3 3 3z" />
    </>
  ),
  CORRESPONDENCE: (
    <>
      <circle cx="12" cy="12" r="6" />
      <path
        d="M12 1v3m0 16v3M1 12h3m16 0h3M4.3 4.3l2.1 2.1m11.2 11.2 2.1 2.1M4.3 19.7l2.1-2.1M17.6 6.4l2.1-2.1"
        stroke="currentColor"
        strokeWidth="2.4"
        strokeLinecap="round"
      />
    </>
  ),
}

/** 시간 버튼·분류 그림. 이름은 aria-label로 읽힌다 (울트라불릿처럼 버튼과 이름이 다르면 label) */
export function TimeModeIcon({ mode, size = 22, label = TIME_CATEGORY_LABELS[mode] }: { mode: TimeMode; size?: number; label?: string }) {
  return (
    <svg
      role="img"
      aria-label={label}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="currentColor"
      className="shrink-0 text-mode [--detail:var(--color-board-light)] dark:text-mode-dark dark:[--detail:#30261f]"
    >
      {MODE_ART[mode]}
    </svg>
  )
}

/** 목록의 시간 표시: 그림 + "3+2". 기타는 그림 없이 이름만 */
export function TimeControlChip({ timeControl }: { timeControl: { time: string; category: string } }) {
  const mode = timeModeOf(timeControl.category)
  const label = TIME_CATEGORY_LABELS[timeControl.category as TimeCategory] ?? timeControl.category
  return (
    <span title={label} className="inline-flex shrink-0 items-center gap-1 text-stone-600 dark:text-stone-300">
      {mode ? <TimeModeIcon mode={mode} label={label} /> : null}
      <span className="tabular-nums">{mode ? timeControl.time : label}</span>
    </span>
  )
}
