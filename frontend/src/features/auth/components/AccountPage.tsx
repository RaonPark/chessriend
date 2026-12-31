import { useState } from 'react'
import { useMe } from '../api/queries'
import { AccountRow } from './AccountRow'
import { AuthDone } from './AuthNotice'
import { ACCOUNT_BTN_SECONDARY } from './authStyles'
import { ChangePasswordForm } from './ChangePasswordForm'
import { NicknameForm } from './NicknameForm'

/** 계정 페이지 — 닉네임·비밀번호 바꾸기. 비밀번호 줄은 이메일로 가입한 계정에만 있다 */
export function AccountPage() {
  const { data: user } = useMe()
  const [passwordChanged, setPasswordChanged] = useState(false)
  /** 한 번에 하나만 연다 */
  const [opened, setOpened] = useState<'nickname' | 'password' | null>(null)
  const close = () => setOpened(null)

  function open(target: 'nickname' | 'password') {
    setPasswordChanged(false)
    setOpened(target)
  }

  if (!user) return null // RequireAuth 가 로그인한 사용자만 들인다

  return (
    <div className="mx-auto max-w-[640px] sm:py-6">
      <h1 className="mb-5 text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">계정</h1>
      {passwordChanged && <div className="mb-4"><AuthDone>비밀번호를 바꿨습니다.</AuthDone></div>}
      <div className="divide-y divide-stone-200 rounded-lg bg-white ring-1 ring-stone-200 dark:divide-stone-800 dark:bg-surface-dark dark:ring-stone-800">
        {opened === 'nickname' ? (
          <NicknameForm nickname={user.nickname} onClose={close} />
        ) : (
          <AccountRow
            label="닉네임"
            value={user.nickname}
            action={<EditButton label="닉네임 바꾸기" onClick={() => open('nickname')} />}
          />
        )}
        <AccountRow label="이메일" value={user.email} />
        {user.hasPassword && (opened === 'password' ? (
          <ChangePasswordForm
            email={user.email}
            onChanged={() => {
              setOpened((now) => (now === 'password' ? null : now)) // 그사이 연 다른 줄은 그대로 둔다
              setPasswordChanged(true)
            }}
            onClose={close}
          />
        ) : (
          <AccountRow
            label="비밀번호"
            value="••••••••"
            action={<EditButton label="비밀번호 바꾸기" onClick={() => open('password')} />}
          />
        ))}
      </div>
    </div>
  )
}

function EditButton({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <button type="button" aria-label={label} onClick={onClick} className={ACCOUNT_BTN_SECONDARY}>
      바꾸기
    </button>
  )
}
