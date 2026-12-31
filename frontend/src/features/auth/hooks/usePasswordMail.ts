import { useState } from 'react'
import { useRequestPasswordReset } from '../api/mutations'
import { RESET_MAIL_RESEND_MS } from '../constants'

export interface PasswordMail {
  send: () => void
  isPending: boolean
  error: Error | null
  /** 다시 보낼 수 있는 시각 (ms). 아직 보내지 않았으면 0 */
  resendAt: number
}

/** 비밀번호를 정하는 메일. 비밀번호 찾기와 같은 메일을 내 주소로 보낸다 */
export function usePasswordMail(email: string): PasswordMail {
  const [resendAt, setResendAt] = useState(0)
  const request = useRequestPasswordReset()

  function send() {
    if (Date.now() < resendAt) return // 방금 보낸 메일이 있다
    request.mutate(email, { onSuccess: () => setResendAt(Date.now() + RESET_MAIL_RESEND_MS) })
  }

  return {
    send,
    isPending: request.isPending,
    error: request.error,
    resendAt,
  }
}
