import { useState, useRef, useEffect } from 'react'

interface DropdownOption {
  value: string
  label: string
}

interface DropdownProps {
  value: string
  options: DropdownOption[]
  placeholder?: string
  disabled?: boolean
  onChange: (value: string) => void
}

export function Dropdown({ value, options, placeholder = '선택', disabled, onChange }: DropdownProps) {
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)

  const selected = options.find((o) => o.value === value)

  useEffect(() => {
    function handleClickOutside(e: MouseEvent) {
      if (ref.current && !ref.current.contains(e.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handleClickOutside)
    return () => document.removeEventListener('mousedown', handleClickOutside)
  }, [])

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        disabled={disabled}
        onClick={() => setOpen(!open)}
        className={`flex w-full items-center justify-between rounded-lg border px-3 py-2 text-left text-sm transition ${
          open
            ? 'border-board-dark ring-1 ring-board-dark'
            : 'border-stone-300 dark:border-stone-600'
        } bg-white disabled:opacity-40 dark:bg-surface-dark dark:text-stone-200`}
      >
        <span className={selected ? 'text-stone-900 dark:text-stone-100' : 'text-stone-400 dark:text-stone-500'}>
          {selected?.label ?? placeholder}
        </span>
        <svg className={`h-4 w-4 text-stone-400 transition ${open ? 'rotate-180' : ''}`} fill="none" viewBox="0 0 24 24" stroke="currentColor">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M19 9l-7 7-7-7" />
        </svg>
      </button>

      {open && !disabled && (
        <div className="absolute z-50 mt-1 max-h-60 w-full overflow-auto rounded-lg border border-stone-200 bg-white py-1 shadow-lg dark:border-stone-700 dark:bg-surface-dark">
          {options.map((opt) => (
            <button
              key={opt.value}
              type="button"
              onClick={() => { onChange(opt.value); setOpen(false) }}
              className={`flex w-full items-center px-3 py-2 text-left text-sm transition ${
                opt.value === value
                  ? 'bg-board-light/60 font-medium text-board-ink dark:bg-board-dark/25 dark:text-board-light'
                  : 'text-stone-700 hover:bg-stone-100 dark:text-stone-300 dark:hover:bg-white/[0.06]'
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>
      )}
    </div>
  )
}
