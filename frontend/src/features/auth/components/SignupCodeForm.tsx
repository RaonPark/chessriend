import { useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useResendSignupCode, useVerifySignup } from '../api/mutations'
import { codeErrorMessage, isAlreadyRegistered, isGone, mailErrorMessage } from '../utils/authErrors'
import type { PendingSignup } from '../utils/pendingSignup'
import { AuthCard } from './AuthCard'
import { AuthError } from './AuthNotice'
import { AUTH_BTN_PRIMARY, AUTH_LINK } from './authStyles'
import { CODE_LENGTH, CodeField } from './CodeField'
import { ResendButton } from './ResendButton'

interface SignupCodeFormProps {
  signup: PendingSignup
  /** 새 코드를 보냈다 */
  onResent: (signup: PendingSignup) => void
  onRestart: () => void
}

export function SignupCodeForm({ signup, onResent, onRestart }: SignupCodeFormProps) {
  const [code, setCode] = useState('')
  const [incomplete, setIncomplete] = useState(false)
  const input = useRef<HTMLInputElement>(null)
  const verify = useVerifySignup()
  const resend = useResendSignupCode()

  /** 10분이 지났거나 5번 틀려서 할 수 있는 일이 다시 받기뿐이다 */
  const expired = isGone(verify.error)
  /** 가입을 시작한 지 하루가 지나 서버에서 지워졌다. 다시 받을 수도 없다 */
  const lost = isGone(resend.error)
  /** 코드는 맞았지만 그 이메일의 계정이 이미 있다. 할 수 있는 일은 로그인뿐이다 */
  const registered = isAlreadyRegistered(verify.error)

  function changeCode(value: string) {
    setCode(value)
    setIncomplete(false)
    if (verify.isError) verify.reset()
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (verify.isPending) return
    if (code.length < CODE_LENGTH) {
      setIncomplete(true)
      input.current?.focus()
      return
    }
    resend.reset() // 앞서 다시 받기에 실패한 문구가 이번 결과를 가리지 않게
    verify.mutate(
      { signupId: signup.signupId, code },
      {
        // 틀린 코드를 골라 두어, 다시 치면 여섯 자리가 한 번에 바뀐다
        onError: () => {
          input.current?.focus()
          input.current?.select()
        },
      },
    )
  }

  function resendCode() {
    resend.mutate(signup.signupId, {
      onSuccess: ({ resendAfterSeconds }) => {
        changeCode('')
        onResent({ ...signup, resendAt: Date.now() + resendAfterSeconds * 1000 })
      },
    })
  }

  const message = errorMessage()
  function errorMessage(): string | null {
    if (registered) return '이미 가입된 이메일입니다. 로그인해 주세요.'
    if (lost) return '가입 시간이 지났습니다. 다시 가입해 주세요.'
    if (resend.isError) return mailErrorMessage(resend.error)
    if (expired) return '이 코드는 더 쓸 수 없습니다. 코드를 다시 받아 주세요.'
    if (verify.isError) return codeErrorMessage(verify.error)
    if (incomplete) return `코드 ${CODE_LENGTH}자리를 입력해 주세요.`
    return null
  }

  return (
    <AuthCard title="인증 코드 입력">
      <p className="text-[16px] font-semibold break-all text-stone-700 dark:text-stone-200">{signup.email}</p>
      {message && <AuthError>{message}</AuthError>}
      {!expired && !lost && !registered && (
        <form onSubmit={submit} noValidate className="space-y-5">
          <CodeField ref={input} value={code} onChange={changeCode} invalid={verify.isError} />
          <button type="submit" disabled={verify.isPending} className={AUTH_BTN_PRIMARY}>
            {verify.isPending ? '확인 중...' : '확인'}
          </button>
        </form>
      )}
      {lost ? (
        <button type="button" onClick={onRestart} className={AUTH_BTN_PRIMARY}>다시 가입하기</button>
      ) : (
        <>
          {registered ? (
            <Link to="/login" className={AUTH_BTN_PRIMARY}>로그인하기</Link>
          ) : (
            <ResendButton
              label="코드 다시 받기"
              resendAt={signup.resendAt}
              pending={resend.isPending}
              onClick={resendCode}
              primary={expired}
            />
          )}
          <div className="text-center">
            <button type="button" onClick={onRestart} className={AUTH_LINK}>이메일 바꾸기</button>
          </div>
        </>
      )}
    </AuthCard>
  )
}
