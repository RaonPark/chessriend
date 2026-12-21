import { useId, useState } from 'react'

interface ThemeTagProps {
  label: string
  description: string
}

// 툴팁 크기 추정값 (w-60 = 240px, 본문 2~3줄) — 펼칠 방향을 고를 때 사용
const TOOLTIP_WIDTH = 240
const TOOLTIP_HEIGHT = 96
const VIEWPORT_MARGIN = 8

type Placement = 'bottom-start' | 'bottom-end' | 'top-start' | 'top-end'

const PLACEMENT_CLASS: Record<Placement, string> = {
  'bottom-start': 'left-0 top-full mt-1.5',
  'bottom-end': 'right-0 top-full mt-1.5',
  'top-start': 'left-0 bottom-full mb-1.5',
  'top-end': 'right-0 bottom-full mb-1.5',
}

/** 태그 위치를 보고 화면 밖으로 나가지 않는 방향 (아래 공간 부족 → 위, 오른쪽 부족 → 왼쪽으로) */
function choosePlacement(el: HTMLElement): Placement {
  const rect = el.getBoundingClientRect()
  const fitsBelow = rect.bottom + TOOLTIP_HEIGHT + VIEWPORT_MARGIN <= window.innerHeight
  const fitsRight = rect.left + TOOLTIP_WIDTH + VIEWPORT_MARGIN <= window.innerWidth
  return `${fitsBelow ? 'bottom' : 'top'}-${fitsRight ? 'start' : 'end'}`
}

/** 전술 테마 태그 — 마우스를 올리거나 키보드로 포커스하면 설명 툴팁 */
export function ThemeTag({ label, description }: ThemeTagProps) {
  const [placement, setPlacement] = useState<Placement | null>(null)
  const tooltipId = useId()
  const show = (e: React.SyntheticEvent<HTMLButtonElement>) => setPlacement(choosePlacement(e.currentTarget))
  const hide = () => setPlacement(null)

  return (
    <span className="relative inline-flex">
      <button
        type="button"
        aria-describedby={placement ? tooltipId : undefined}
        onMouseEnter={show}
        onMouseLeave={hide}
        onFocus={show}
        onBlur={hide}
        className="cursor-help rounded-full bg-board-light/70 px-2 py-0.5 text-[12px] font-semibold text-board-ink transition hover:bg-board-light dark:bg-board-dark/25 dark:text-board-light dark:hover:bg-board-dark/40"
      >
        {label}
      </button>
      {placement && (
        <span
          id={tooltipId}
          role="tooltip"
          className={`pointer-events-none absolute ${PLACEMENT_CLASS[placement]} z-20 w-60 rounded-lg border border-stone-200 bg-white p-3 text-left text-xs leading-relaxed text-stone-700 shadow-lg dark:border-stone-700 dark:bg-surface-dark dark:text-stone-200`}
        >
          <span className="mb-1 block font-semibold text-brand dark:text-brand-dark">{label}</span>
          {description}
        </span>
      )}
    </span>
  )
}
