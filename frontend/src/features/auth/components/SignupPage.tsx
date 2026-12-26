import { useState } from 'react'
import { clearPendingSignup, loadPendingSignup, savePendingSignup, type PendingSignup } from '../utils/pendingSignup'
import { SignupCodeForm } from './SignupCodeForm'
import { SignupForm } from './SignupForm'

/** 가입 → 메일로 받은 코드 입력. 시안 docs/mockups/login-ui.html A안 */
export function SignupPage() {
  const [pending, setPending] = useState(loadPendingSignup)
  /** 가입 화면으로 돌아왔을 때 이메일을 다시 치지 않게 */
  const [lastEmail, setLastEmail] = useState('')

  function wait(signup: PendingSignup) {
    savePendingSignup(signup)
    setPending(signup)
  }

  function restart(email: string) {
    clearPendingSignup()
    setLastEmail(email)
    setPending(null)
  }

  if (!pending) return <SignupForm initialEmail={lastEmail} onStarted={wait} />
  return <SignupCodeForm signup={pending} onResent={wait} onRestart={() => restart(pending.email)} />
}
