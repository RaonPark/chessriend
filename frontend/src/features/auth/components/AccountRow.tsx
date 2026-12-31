import type { FormEvent, ReactNode } from 'react'
import { ACCOUNT_BTN_PRIMARY, ACCOUNT_BTN_SECONDARY } from './authStyles'

interface AccountRowProps {
  label: ReactNode
  value: string
  /** 아직 없는 값(「없음」, 「연결 안 됨」)이면 흐리게 */
  muted?: boolean
  action?: ReactNode
  /** 줄 아래의 알림 */
  children?: ReactNode
}

/** 계정 카드의 한 줄 — 이름 · 지금 값 · 버튼. 좁은 화면에서는 이름 아래에 값이 온다 */
export function AccountRow({ label, value, muted = false, action, children }: AccountRowProps) {
  return (
    <div className="px-5 py-4 sm:px-6">
      <div className="flex min-h-9 items-center gap-3">
        <div className="min-w-0 flex-1 sm:flex sm:items-center">
          <p className="shrink-0 text-[13px] font-bold text-stone-800 sm:w-[120px] dark:text-stone-100">{label}</p>
          <p
            className={`mt-0.5 truncate text-[14px] sm:mt-0 ${
              muted ? 'text-stone-400 dark:text-stone-500' : 'text-stone-700 dark:text-stone-200'
            }`}
          >
            {value}
          </p>
        </div>
        {action}
      </div>
      {children && <div className="mt-3">{children}</div>}
    </div>
  )
}

interface AccountRowFormProps {
  submitLabel: string
  pendingLabel: string
  pending: boolean
  onSubmit: () => void
  onCancel: () => void
  children: ReactNode
}

/** 「바꾸기」를 누르면 그 줄 자리에 펼쳐지는 입력칸 */
export function AccountRowForm({ submitLabel, pendingLabel, pending, onSubmit, onCancel, children }: AccountRowFormProps) {
  function submit(event: FormEvent) {
    event.preventDefault()
    if (!pending) onSubmit()
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-4 px-5 py-5 sm:px-6">
      {children}
      <div className="flex justify-end gap-2">
        {/* 이미 보낸 요청은 되돌릴 수 없다 */}
        <button type="button" onClick={onCancel} disabled={pending} className={ACCOUNT_BTN_SECONDARY}>취소</button>
        <button type="submit" disabled={pending} className={ACCOUNT_BTN_PRIMARY}>
          {pending ? pendingLabel : submitLabel}
        </button>
      </div>
    </form>
  )
}
