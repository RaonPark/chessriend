import { useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useConfirmPasswordReset } from '../api/mutations'
import { isGone } from '../utils/authErrors'
import { newPasswordError } from '../utils/credentials'
import { AuthCard } from './AuthCard'
import { AuthField } from './AuthField'
import { AuthError } from './AuthNotice'
import { AUTH_BTN_PRIMARY } from './authStyles'

/**
 * 메일의 재설정 링크(`/reset-password#token=…`)로 연다. 백엔드 PasswordResetService.RESET_PATH 와 짝.
 * 시안 docs/mockups/login-ui.html A안
 */
export function ResetPasswordPage() {
  const { hash } = useLocation()
  const token = new URLSearchParams(hash.slice(1)).get('token')
  if (!token) return <UnusableLink />
  // 같은 탭에서 다른 링크를 열면 # 뒤만 바뀌어 화면이 남는다. key로 앞 링크의 결과를 버린다
  return <ResetPasswordForm key={token} token={token} />
}

function UnusableLink() {
  return (
    <AuthCard title="새 비밀번호">
      <AuthError>이 링크는 더 쓸 수 없습니다. 재설정 메일을 다시 받아 주세요.</AuthError>
      <Link to="/forgot-password" className={AUTH_BTN_PRIMARY}>재설정 메일 받기</Link>
    </AuthCard>
  )
}

function ResetPasswordForm({ token }: { token: string }) {
  const navigate = useNavigate()
  const [password, setPassword] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const confirm = useConfirmPasswordReset()

  if (isGone(confirm.error)) return <UnusableLink />

  const error = newPasswordError(password)

  function submit(event: FormEvent) {
    event.preventDefault()
    setSubmitted(true)
    if (error || confirm.isPending) return
    confirm.mutate(
      { token, password },
      { onSuccess: () => navigate('/login', { replace: true, state: { passwordReset: true } }) },
    )
  }

  return (
    <AuthCard title="새 비밀번호">
      <form onSubmit={submit} noValidate className="space-y-5">
        {confirm.isError && <AuthError>비밀번호 변경에 실패했습니다. 다시 시도해 주세요.</AuthError>}
        <AuthField
          label="비밀번호"
          type="password"
          name="password"
          autoComplete="new-password"
          placeholder="8자 이상"
          autoFocus
          value={password}
          onChange={setPassword}
          error={submitted ? error : undefined}
        />
        <button type="submit" disabled={confirm.isPending} className={AUTH_BTN_PRIMARY}>
          {confirm.isPending ? '바꾸는 중...' : '바꾸기'}
        </button>
      </form>
    </AuthCard>
  )
}
