import { useState } from 'react'
import { useChangeNickname } from '../api/mutations'
import { MAX_NICKNAME_LENGTH, nicknameError } from '../utils/credentials'
import { AccountRowForm } from './AccountRow'
import { AuthField } from './AuthField'
import { AuthError } from './AuthNotice'

export function NicknameForm({ nickname, onClose }: { nickname: string; onClose: () => void }) {
  const [value, setValue] = useState(nickname)
  const [submitted, setSubmitted] = useState(false)
  const change = useChangeNickname()
  const error = nicknameError(value)

  function submit() {
    setSubmitted(true)
    if (!error) change.mutate(value, { onSuccess: onClose })
  }

  return (
    <AccountRowForm submitLabel="저장" pendingLabel="저장 중..." pending={change.isPending} onSubmit={submit} onCancel={onClose}>
      {change.isError && <AuthError>닉네임 변경에 실패했습니다. 다시 시도해 주세요.</AuthError>}
      <AuthField
        label="닉네임"
        type="text"
        name="nickname"
        autoComplete="nickname"
        maxLength={MAX_NICKNAME_LENGTH}
        autoFocus
        value={value}
        onChange={setValue}
        error={submitted ? error : undefined}
      />
    </AccountRowForm>
  )
}
