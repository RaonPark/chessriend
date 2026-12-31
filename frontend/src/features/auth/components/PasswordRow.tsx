import { useSecondsUntil } from '../hooks/useSecondsUntil'
import type { PasswordMail } from '../hooks/usePasswordMail'
import { mailErrorMessage } from '../utils/authErrors'
import { AccountRow } from './AccountRow'
import { AuthDone, AuthError } from './AuthNotice'
import { ACCOUNT_BTN_SECONDARY } from './authStyles'

interface PasswordRowProps {
  hasPassword: boolean
  mail: PasswordMail
  onEdit: () => void
}

/** 비밀번호가 없으면(구글로만 가입) 메일의 링크에서 만든다 */
export function PasswordRow({ hasPassword, mail, onEdit }: PasswordRowProps) {
  if (hasPassword) {
    return (
      <AccountRow
        label="비밀번호"
        value="••••••••"
        action={
          <button type="button" aria-label="비밀번호 바꾸기" onClick={onEdit} className={ACCOUNT_BTN_SECONDARY}>
            바꾸기
          </button>
        }
      />
    )
  }
  return (
    <AccountRow label="비밀번호" value="없음" muted action={<CreateButton mail={mail} />}>
      {mail.error
        ? <AuthError>{mailErrorMessage(mail.error)}</AuthError>
        : mail.resendAt > 0 && <AuthDone>메일을 보냈습니다. 메일의 링크에서 비밀번호를 정해 주세요.</AuthDone>}
    </AccountRow>
  )
}

/** 보낸 뒤에는 다시 보낼 수 있을 때까지 남은 초를 보여 준다 */
function CreateButton({ mail }: { mail: PasswordMail }) {
  const seconds = useSecondsUntil(mail.resendAt)
  const label = mail.isPending ? '보내는 중...' : seconds > 0 ? `${seconds}초` : '만들기'
  return (
    <button
      type="button"
      aria-label={label === '만들기' ? '비밀번호 만들기' : undefined}
      onClick={mail.send}
      disabled={mail.isPending || seconds > 0}
      className={ACCOUNT_BTN_SECONDARY}
    >
      {label}
    </button>
  )
}
