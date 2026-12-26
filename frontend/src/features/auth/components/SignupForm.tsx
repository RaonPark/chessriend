import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useStartSignup } from '../api/mutations'
import { mailErrorMessage } from '../utils/authErrors'
import { emailError, newPasswordError } from '../utils/credentials'
import type { PendingSignup } from '../utils/pendingSignup'
import { AuthCard } from './AuthCard'
import { AuthField } from './AuthField'
import { AuthError } from './AuthNotice'
import { AUTH_BTN_PRIMARY, AUTH_LINK } from './authStyles'
import { GoogleLoginLink, OrDivider } from './GoogleLoginLink'

interface SignupFormProps {
  initialEmail: string
  /** 코드 메일을 보냈다 */
  onStarted: (signup: PendingSignup) => void
}

export function SignupForm({ initialEmail, onStarted }: SignupFormProps) {
  const [email, setEmail] = useState(initialEmail)
  const [password, setPassword] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const start = useStartSignup()

  const errors = { email: emailError(email), password: newPasswordError(password) }

  function submit(event: FormEvent) {
    event.preventDefault()
    setSubmitted(true)
    if (errors.email || errors.password || start.isPending) return
    start.mutate(
      { email, password },
      {
        onSuccess: ({ signupId, resendAfterSeconds }) =>
          onStarted({ signupId, email: email.trim(), resendAt: Date.now() + resendAfterSeconds * 1000 }),
      },
    )
  }

  return (
    <AuthCard title="회원가입">
      <GoogleLoginLink label="Google로 계속하기" />
      <OrDivider />
      <form onSubmit={submit} noValidate className="space-y-5">
        {start.isError && <AuthError>{mailErrorMessage(start.error)}</AuthError>}
        <AuthField
          label="이메일"
          type="email"
          name="email"
          autoComplete="email"
          value={email}
          onChange={setEmail}
          error={submitted ? errors.email : undefined}
        />
        <AuthField
          label="비밀번호"
          type="password"
          name="password"
          autoComplete="new-password"
          placeholder="8자 이상"
          value={password}
          onChange={setPassword}
          error={submitted ? errors.password : undefined}
        />
        <button type="submit" disabled={start.isPending} className={AUTH_BTN_PRIMARY}>
          {start.isPending ? '메일 보내는 중...' : '가입하기'}
        </button>
      </form>
      <div className="text-center">
        <Link to="/login" className={AUTH_LINK}>로그인으로</Link>
      </div>
    </AuthCard>
  )
}
