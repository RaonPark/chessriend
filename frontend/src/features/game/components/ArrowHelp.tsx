import { useId, useState } from 'react'
import { Icon } from '@/shared/components/Icon'
import { ARROW_COLORS, BEST_MOVE_ARROW_COLOR } from '../utils/arrows'

interface ArrowHelpProps {
  /** 엔진 최선수 화살표가 켜져 있으면 그 색도 함께 안내 */
  showBestMove?: boolean
}

/**
 * 보드에 화살표 그리는 법 안내 — 아이콘에 마우스를 올리거나 포커스하면 바로 뜬다.
 * 브라우저 기본 툴팁(title)은 늦게 뜨거나 안 보여서 직접 그린다.
 */
export function ArrowHelp({ showBestMove = false }: ArrowHelpProps) {
  const [open, setOpen] = useState(false)
  const tooltipId = useId()
  const colors: [string, string][] = [
    [ARROW_COLORS.primary, '우클릭 드래그'],
    [ARROW_COLORS.secondary, 'Shift + 우클릭 드래그'],
    [ARROW_COLORS.tertiary, 'Ctrl + 우클릭 드래그'],
    ...(showBestMove ? [[BEST_MOVE_ARROW_COLOR, '엔진 최선수 (설정에서 끌 수 있음)'] as [string, string]] : []),
  ]

  return (
    <span className="relative inline-flex">
      <button
        type="button"
        aria-label="화살표 그리는 법"
        aria-describedby={open ? tooltipId : undefined}
        onMouseEnter={() => setOpen(true)}
        onMouseLeave={() => setOpen(false)}
        onFocus={() => setOpen(true)}
        onBlur={() => setOpen(false)}
        className="inline-flex h-7 w-7 items-center justify-center rounded-md text-stone-400 transition hover:bg-stone-100 hover:text-stone-700 dark:text-stone-500 dark:hover:bg-white/[0.06] dark:hover:text-stone-200"
      >
        <Icon name="help" />
      </button>
      {open && (
        <span
          id={tooltipId}
          role="tooltip"
          className="absolute right-0 top-full z-20 mt-1.5 w-56 rounded-lg bg-white p-3 text-left text-[12px] leading-5 text-stone-700 shadow-lg ring-1 ring-stone-200 dark:bg-surface-dark dark:text-stone-200 dark:ring-stone-700"
        >
          <span className="mb-1 block font-bold text-stone-900 dark:text-stone-50">보드에 화살표 그리기</span>
          {colors.map(([color, text]) => (
            <span key={text} className="flex items-center gap-1.5">
              <span className="inline-block h-2 w-2 shrink-0 rounded-full" style={{ backgroundColor: color }} />
              {text}
            </span>
          ))}
          <span className="mt-1 block text-stone-500 dark:text-stone-400">같은 화살표를 다시 그리면 지워집니다.</span>
        </span>
      )}
    </span>
  )
}
