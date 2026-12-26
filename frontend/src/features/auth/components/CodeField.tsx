import type { Ref } from 'react'
import '../auth.css'

export const CODE_LENGTH = 6

interface CodeFieldProps {
  value: string
  onChange: (value: string) => void
  invalid: boolean
  ref?: Ref<HTMLInputElement>
}

/**
 * 인증 코드 6자리. 밑줄 여섯 개로 보이지만 실제 입력칸은 그 위에 투명하게 겹친 하나다.
 * 그래서 붙여넣기·지우기·문자 자동 완성(one-time-code)·화면 읽기 프로그램이 보통 입력칸처럼 동작한다.
 */
export function CodeField({ value, onChange, invalid, ref }: CodeFieldProps) {
  return (
    <div className="relative">
      <input
        ref={ref}
        type="text"
        inputMode="numeric"
        autoComplete="one-time-code"
        aria-label="인증 코드 6자리"
        aria-invalid={invalid || undefined}
        autoFocus
        value={value}
        // "418 203"·"418-203"처럼 붙여 넣어도 숫자만 남긴다
        onChange={(event) => onChange(event.target.value.replace(/\D/g, '').slice(0, CODE_LENGTH))}
        className="code-input absolute inset-0 z-10 h-full w-full cursor-text opacity-0"
      />
      <div
        aria-hidden
        className={`code-slots grid grid-cols-6 gap-2.5 ${invalid ? 'text-loss dark:text-loss-dark' : 'text-stone-900 dark:text-stone-50'}`}
      >
        {Array.from({ length: CODE_LENGTH }, (_, index) => (
          <span
            key={index}
            data-next={index === value.length || undefined}
            className={`flex h-14 items-center justify-center border-b-2 text-[28px] font-bold leading-none tabular-nums ${
              invalid ? 'border-loss dark:border-loss-dark' : 'border-stone-300 dark:border-stone-600'
            }`}
          >
            {value[index]}
          </span>
        ))}
      </div>
    </div>
  )
}
