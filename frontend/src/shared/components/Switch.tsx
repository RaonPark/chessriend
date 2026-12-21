interface SwitchProps {
  checked: boolean
  onChange: (checked: boolean) => void
  /** 스위치 옆 글자이자 읽기 도구가 읽는 이름 */
  label: string
  /** 감싼 버튼의 크기·여백 (메뉴 안이면 w-full 등) */
  className?: string
}

/** 켜고 끄는 스위치 (role="switch") — 켜면 호두나무색. 「분석한 게임만」·「푼 퍼즐 포함」 */
export function Switch({ checked, onChange, label, className = 'h-9 px-2' }: SwitchProps) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={() => onChange(!checked)}
      className={`inline-flex items-center gap-2 rounded-md text-[13px] font-semibold text-stone-700 transition hover:bg-stone-100 dark:text-stone-200 dark:hover:bg-white/5 ${className}`}
    >
      <span
        aria-hidden
        className={`flex h-[18px] w-8 shrink-0 items-center rounded-full p-0.5 transition ${
          checked ? 'justify-end bg-brand dark:bg-brand-dark' : 'bg-stone-300 dark:bg-stone-600'
        }`}
      >
        <span className="h-3.5 w-3.5 rounded-full bg-white shadow-sm" />
      </span>
      {label}
    </button>
  )
}
