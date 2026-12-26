import { useId, type InputHTMLAttributes } from 'react'

interface AuthFieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id' | 'className' | 'onChange'> {
  label: string
  /** 입력칸 아래에 보여 줄 오류 */
  error?: string
  /** 오류 문구 없이 테두리만 빨갛게 (문구는 위의 알림에 있을 때) */
  invalid?: boolean
  onChange: (value: string) => void
}

export function AuthField({ label, error, invalid = false, onChange, ...input }: AuthFieldProps) {
  const id = useId()
  const errorId = `${id}-error`
  const bad = invalid || error !== undefined

  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-[13px] font-bold text-stone-800 dark:text-stone-100">
        {label}
      </label>
      <input
        {...input}
        id={id}
        onChange={(event) => onChange(event.target.value)}
        aria-invalid={bad || undefined}
        aria-describedby={error ? errorId : undefined}
        className={`h-11 w-full rounded-md border bg-white px-3 text-[14px] text-stone-900 outline-none placeholder:text-stone-400 focus:border-brand focus:ring-2 focus:ring-brand/20 dark:bg-page-dark dark:text-stone-100 dark:placeholder:text-stone-500 dark:focus:border-brand-dark dark:focus:ring-brand-dark/20 ${
          bad ? 'border-loss dark:border-loss-dark' : 'border-stone-300 dark:border-stone-700'
        }`}
      />
      {error && (
        <p id={errorId} className="mt-1.5 text-[13px] font-semibold text-loss dark:text-loss-dark">
          {error}
        </p>
      )}
    </div>
  )
}
