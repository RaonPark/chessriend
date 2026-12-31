import { useState } from 'react'
import { useChangePassword } from '../api/mutations'
import { passwordCheckError } from '../utils/authErrors'
import { newPasswordError } from '../utils/credentials'
import { AccountRowForm } from './AccountRow'
import { AuthField } from './AuthField'
import { AuthError } from './AuthNotice'

interface ChangePasswordFormProps {
  email: string
  onChanged: () => void
  onClose: () => void
}

export function ChangePasswordForm({ email, onChanged, onClose }: ChangePasswordFormProps) {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const change = useChangePassword(onChanged)

  const errors = {
    current: current === '' ? '비밀번호를 입력해 주세요.' : undefined,
    next: newPasswordError(next),
  }
  const rejected = passwordCheckError(change.error)

  function submit() {
    setSubmitted(true)
    if (!errors.current && !errors.next) change.mutate({ currentPassword: current, newPassword: next })
  }

  return (
    <AccountRowForm submitLabel="바꾸기" pendingLabel="바꾸는 중..." pending={change.isPending} onSubmit={submit} onCancel={onClose}>
      {change.isError && !rejected && <AuthError>비밀번호 변경에 실패했습니다. 다시 시도해 주세요.</AuthError>}
      {/* 비밀번호 관리자가 어느 계정의 비밀번호인지 알게 하는 보이지 않는 칸 */}
      <input type="email" name="email" autoComplete="username" value={email} readOnly hidden />
      <AuthField
        label="지금 비밀번호"
        type="password"
        name="current-password"
        autoComplete="current-password"
        autoFocus
        value={current}
        onChange={(value) => {
          setCurrent(value)
          // 고치기 시작하면 「맞지 않습니다」를 지운다. 보내는 중에 부르면 성공했을 때의 처리가 사라진다
          if (change.isError) change.reset()
        }}
        error={rejected ?? (submitted ? errors.current : undefined)}
      />
      <AuthField
        label="새 비밀번호"
        type="password"
        name="new-password"
        autoComplete="new-password"
        placeholder="8자 이상"
        value={next}
        onChange={setNext}
        error={submitted ? errors.next : undefined}
      />
    </AccountRowForm>
  )
}
