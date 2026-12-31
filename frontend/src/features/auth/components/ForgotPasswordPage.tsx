import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useRequestPasswordReset } from '../api/mutations'
import { mailErrorMessage } from '../utils/authErrors'
import { emailError } from '../utils/credentials'
import { AuthCard } from './AuthCard'
import { AuthField } from './AuthField'
import { AuthError } from './AuthNotice'
import { AUTH_BTN_PRIMARY, AUTH_LINK } from './authStyles'
import { ResendButton } from './ResendButton'

/** 백엔드 AuthMailLimiter.RESEND_AFTER 와 짝 */
const RESEND_AFTER_MS = 60_000

/** 비밀번호 재설정 메일 요청. 가입되지 않은 이메일이어도 같은 화면이 나온다. 시안 docs/mockups/login-ui.html A안 */
export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [submitted, setSubmitted] = useState(false)
  /** 메일을 보냈으면 다시 보낼 수 있는 시각 (ms) */
  const [resendAt, setResendAt] = useState<number | null>(null)
  const request = useRequestPasswordReset()

  const error = emailError(email)

  function send() {
    request.mutate(email, { onSuccess: () => setResendAt(Date.now() + RESEND_AFTER_MS) })
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    setSubmitted(true)
    if (!error && !request.isPending) send()
  }

  const failed = request.isError && <AuthError>{mailErrorMessage(request.error)}</AuthError>
  const toLogin = (
    <div className="text-center">
      <Link to="/login" className={AUTH_LINK}>로그인으로</Link>
    </div>
  )

  if (resendAt !== null) {
    return (
      <AuthCard title="메일을 확인해 주세요">
        <p className="text-[16px] font-semibold break-all text-stone-700 dark:text-stone-200">{email.trim()}</p>
        {failed}
        <ResendButton label="메일 다시 보내기" resendAt={resendAt} pending={request.isPending} onClick={send} />
        {toLogin}
      </AuthCard>
    )
  }

  return (
    <AuthCard title="비밀번호 찾기">
      <form onSubmit={submit} noValidate className="space-y-5">
        {failed}
        <AuthField
          label="이메일"
          type="email"
          name="email"
          autoComplete="email"
          value={email}
          onChange={setEmail}
          error={submitted ? error : undefined}
        />
        <button type="submit" disabled={request.isPending} className={AUTH_BTN_PRIMARY}>
          {request.isPending ? '메일 보내는 중...' : '재설정 메일 받기'}
        </button>
      </form>
      {toLogin}
    </AuthCard>
  )
}
