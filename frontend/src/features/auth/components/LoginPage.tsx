import { useState, type FormEvent } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { useLogin } from '../api/mutations'
import { loginErrorMessage } from '../utils/authErrors'
import { emailError } from '../utils/credentials'
import { AuthCard } from './AuthCard'
import { AuthField } from './AuthField'
import { AuthDone, AuthError } from './AuthNotice'
import { AUTH_BTN_PRIMARY, AUTH_LINK } from './authStyles'
import { GoogleLoginLink, OrDivider } from './GoogleLoginLink'

/** 로그인 페이지. 시안 docs/mockups/login-ui.html A안 */
export function LoginPage() {
  const [params] = useSearchParams()
  const googleError = googleErrorMessage(params.get('error'))

  return (
    <AuthCard title="로그인">
      {googleError && <AuthError>{googleError}</AuthError>}
      <GoogleLoginLink label="Google로 로그인" />
      <OrDivider />
      <EmailLoginForm />
      <div className="flex justify-between">
        <Link to="/signup" className={AUTH_LINK}>회원가입</Link>
        <Link to="/forgot-password" className={AUTH_LINK}>비밀번호 찾기</Link>
      </div>
    </AuthCard>
  )
}

/** 백엔드 SocialLoginHandler 의 FAILURE_PATH·REGISTERED_PATH 와 짝 */
function googleErrorMessage(error: string | null): string | undefined {
  switch (error) {
    case 'google': return '구글 로그인에 실패했습니다. 다시 시도해 주세요.'
    // 그 이메일의 계정이 있지만 이 구글 계정을 이을 수 없다. 다시 눌러도 같다
    case 'registered': return '이메일과 비밀번호로 로그인해 주세요.'
    default: return undefined
  }
}

function EmailLoginForm() {
  const { state } = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const login = useLogin()

  const errors = {
    email: emailError(email),
    password: password === '' ? '비밀번호를 입력해 주세요.' : undefined,
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    setSubmitted(true)
    if (errors.email || errors.password || login.isPending) return
    // 틀렸으면 비밀번호만 비워 바로 다시 칠 수 있게 한다
    login.mutate({ email, password }, { onError: () => { setPassword(''); setSubmitted(false) } })
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-5">
      {login.isError && <AuthError>{loginErrorMessage(login.error)}</AuthError>}
      {/* ResetPasswordPage 가 비밀번호를 바꾼 뒤 넘긴다 */}
      {!login.isError && state?.passwordReset === true && (
        <AuthDone>비밀번호를 바꿨습니다. 새 비밀번호로 로그인해 주세요.</AuthDone>
      )}
      <AuthField
        label="이메일"
        type="email"
        name="email"
        autoComplete="email"
        value={email}
        onChange={setEmail}
        error={submitted ? errors.email : undefined}
        invalid={login.isError}
      />
      <AuthField
        label="비밀번호"
        type="password"
        name="password"
        autoComplete="current-password"
        value={password}
        onChange={setPassword}
        error={submitted ? errors.password : undefined}
        invalid={login.isError}
      />
      <button type="submit" disabled={login.isPending} className={AUTH_BTN_PRIMARY}>
        {login.isPending ? '로그인 중...' : '로그인'}
      </button>
    </form>
  )
}
