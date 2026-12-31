import { useState, type FormEvent } from 'react'
import { DialogFrame } from '@/shared/components/DialogFrame'
import { BTN_PRIMARY, BTN_SECONDARY } from '@/shared/styles/buttonStyles'
import { useStartGoogleLink, useUnlinkGoogle } from '../api/mutations'
import { passwordCheckError } from '../utils/authErrors'
import { leaveTo } from '../utils/leaveTo'
import { AuthField } from './AuthField'
import { AuthError } from './AuthNotice'
import { ACCOUNT_BTN_DANGER, ACCOUNT_BTN_PRIMARY, ACCOUNT_BTN_SECONDARY } from './authStyles'
import { UsernameHint } from './UsernameHint'

interface DialogProps {
  email: string
  onClose: () => void
}

/** 비밀번호가 맞으면 구글로 떠난다. 결과는 계정 페이지의 `?google=` 로 돌아온다 */
export function LinkGoogleDialog({ email, onClose }: DialogProps) {
  const link = useStartGoogleLink()
  return (
    <PasswordDialog
      title="구글 연결"
      email={email}
      submitLabel="연결"
      submitClassName={ACCOUNT_BTN_PRIMARY}
      // 구글 화면이 열릴 때까지 다시 누르지 못하게 한다
      pending={link.isPending || link.isSuccess}
      error={link.error}
      failure="구글 연결에 실패했습니다. 다시 시도해 주세요."
      onClearError={link.reset}
      // 여기서 넘긴 콜백은 창을 닫으면 불리지 않는다 — 취소한 뒤에 구글로 넘어가지 않는다
      onSubmit={(password) => link.mutate(password, { onSuccess: ({ authorizationUrl }) => leaveTo(authorizationUrl) })}
      onClose={onClose}
    />
  )
}

export function UnlinkGoogleDialog({ email, onClose }: DialogProps) {
  const unlink = useUnlinkGoogle()
  return (
    <PasswordDialog
      title="구글 연결 끊기"
      email={email}
      submitLabel="끊기"
      submitClassName={ACCOUNT_BTN_DANGER}
      pending={unlink.isPending}
      locked={unlink.isPending}
      error={unlink.error}
      failure="구글 연결 끊기에 실패했습니다. 다시 시도해 주세요."
      onClearError={unlink.reset}
      onSubmit={(password) => unlink.mutate(password, { onSuccess: onClose })}
      onClose={onClose}
    />
  )
}

/** 비밀번호가 없는 계정은 구글을 끊으면 로그인할 방법이 없다 */
export function PasswordNeededDialog({ onCreate, onClose }: { onCreate: () => void; onClose: () => void }) {
  const size = 'h-9 w-[124px] !px-0 !py-0'
  return (
    <DialogFrame title="구글 연결 끊기" onClose={onClose}>
      <p className="mt-2 text-sm text-stone-600 dark:text-stone-300">비밀번호를 먼저 만들어 주세요.</p>
      <div className="mt-6 flex justify-end gap-2">
        <button type="button" onClick={onClose} className={`${BTN_SECONDARY} ${size}`}>취소</button>
        <button type="button" onClick={onCreate} className={`${BTN_PRIMARY} ${size}`}>비밀번호 만들기</button>
      </div>
    </DialogFrame>
  )
}

interface PasswordDialogProps extends DialogProps {
  title: string
  submitLabel: string
  submitClassName: string
  pending: boolean
  /** 보낸 뒤에는 취소할 수 없는 일 */
  locked?: boolean
  error: Error | null
  /** 비밀번호 문제가 아닌 실패의 문구 */
  failure: string
  onClearError: () => void
  onSubmit: (password: string) => void
}

function PasswordDialog({
  title, email, submitLabel, submitClassName, pending, locked = false, error, failure, onClearError, onSubmit, onClose,
}: PasswordDialogProps) {
  const [password, setPassword] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const rejected = passwordCheckError(error)
  const empty = submitted && password === '' ? '비밀번호를 입력해 주세요.' : undefined

  function submit(event: FormEvent) {
    event.preventDefault()
    setSubmitted(true)
    if (password !== '' && !pending) onSubmit(password)
  }

  return (
    <DialogFrame title={title} onClose={onClose} locked={locked}>
      <form onSubmit={submit} noValidate className="mt-4 space-y-4">
        {error && !rejected && <AuthError>{failure}</AuthError>}
        <UsernameHint email={email} />
        <AuthField
          label="비밀번호"
          type="password"
          name="password"
          autoComplete="current-password"
          autoFocus
          value={password}
          onChange={(value) => {
            setPassword(value)
            // 고치기 시작하면 「맞지 않습니다」를 지운다. 보내는 중에 부르면 성공했을 때의 처리가 사라진다
            if (error) onClearError()
          }}
          error={rejected ?? empty}
        />
        <div className="flex justify-end gap-2 pt-2">
          <button type="button" onClick={onClose} disabled={locked} className={ACCOUNT_BTN_SECONDARY}>취소</button>
          <button type="submit" disabled={pending} className={submitClassName}>
            {pending ? '확인 중...' : submitLabel}
          </button>
        </div>
      </form>
    </DialogFrame>
  )
}
