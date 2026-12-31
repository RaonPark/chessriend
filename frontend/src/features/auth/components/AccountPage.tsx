import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { useAccount, useMe } from '../api/queries'
import { usePasswordMail } from '../hooks/usePasswordMail'
import type { Account, GoogleLinkOutcome } from '../types/account'
import type { User } from '../types/user'
import { AccountRow } from './AccountRow'
import { AuthDone, AuthError } from './AuthNotice'
import { ACCOUNT_BTN_SECONDARY } from './authStyles'
import { ChangePasswordForm } from './ChangePasswordForm'
import { LinkGoogleDialog, PasswordNeededDialog, UnlinkGoogleDialog } from './GoogleLinkDialogs'
import { GoogleLogo } from './GoogleLogo'
import { NicknameForm } from './NicknameForm'
import { PasswordRow } from './PasswordRow'

/** 계정 페이지 — 닉네임·비밀번호 바꾸기, 구글 연결. 시안 docs/mockups/account-ui.html A안 */
export function AccountPage() {
  const { data: me } = useMe()
  const { data: account, error, refetch } = useAccount()

  return (
    <div className="mx-auto max-w-[640px] sm:py-6">
      <h1 className="mb-5 text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">계정</h1>
      {me && account
        ? <AccountCard user={me} account={account} />
        : error
          ? <ErrorMessage message="계정을 불러오지 못했습니다." onRetry={() => refetch()} />
          : <LoadingSpinner />}
    </div>
  )
}

type Notice = GoogleLinkOutcome | 'passwordChanged'

const NOTICES: Record<Notice, { Box: typeof AuthDone; text: string }> = {
  passwordChanged: { Box: AuthDone, text: '비밀번호를 바꿨습니다.' },
  linked: { Box: AuthDone, text: '구글 계정을 연결했습니다.' },
  used: { Box: AuthError, text: '다른 계정에 연결된 구글 계정입니다.' },
  failed: { Box: AuthError, text: '구글 연결에 실패했습니다. 다시 시도해 주세요.' },
}

/** 한 번에 하나만 연다 */
type Opened = 'nickname' | 'password' | 'link' | 'unlink' | 'passwordNeeded'

function AccountCard({ user, account }: { user: User; account: Account }) {
  const [notice, setNotice] = useState<Notice | null>(useGoogleLinkOutcome())
  const [opened, setOpened] = useState<Opened | null>(null)
  const mail = usePasswordMail(user.email)
  const close = () => setOpened(null)

  function open(target: Opened) {
    setNotice(null)
    setOpened(target)
  }

  const shown = notice && NOTICES[notice]
  return (
    <>
      {shown && <div className="mb-4"><shown.Box>{shown.text}</shown.Box></div>}
      <div className="divide-y divide-stone-200 rounded-lg bg-white ring-1 ring-stone-200 dark:divide-stone-800 dark:bg-surface-dark dark:ring-stone-800">
        {opened === 'nickname' ? (
          <NicknameForm nickname={user.nickname} onClose={close} />
        ) : (
          <AccountRow
            label="닉네임"
            value={user.nickname}
            action={
              <button type="button" aria-label="닉네임 바꾸기" onClick={() => open('nickname')} className={ACCOUNT_BTN_SECONDARY}>
                바꾸기
              </button>
            }
          />
        )}
        <AccountRow label="이메일" value={user.email} />
        {opened === 'password' ? (
          <ChangePasswordForm
            email={user.email}
            onChanged={() => {
              setOpened((now) => (now === 'password' ? null : now)) // 그사이 연 다른 줄은 그대로 둔다
              setNotice('passwordChanged')
            }}
            onClose={close}
          />
        ) : (
          <PasswordRow hasPassword={account.hasPassword} mail={mail} onEdit={() => open('password')} />
        )}
        <GoogleRow
          google={account.google}
          onLink={() => open('link')}
          onUnlink={() => open(account.hasPassword ? 'unlink' : 'passwordNeeded')}
        />
      </div>
      {opened === 'link' && <LinkGoogleDialog email={user.email} onClose={close} />}
      {opened === 'unlink' && <UnlinkGoogleDialog email={user.email} onClose={close} />}
      {opened === 'passwordNeeded' && (
        <PasswordNeededDialog
          onCreate={() => {
            close()
            mail.send()
          }}
          onClose={close}
        />
      )}
    </>
  )
}

interface GoogleRowProps {
  google: Account['google']
  onLink: () => void
  onUnlink: () => void
}

function GoogleRow({ google, onLink, onUnlink }: GoogleRowProps) {
  return (
    <AccountRow
      label={<span className="inline-flex items-center gap-2"><GoogleLogo />Google</span>}
      value={google ? google.email ?? '연결됨' : '연결 안 됨'}
      muted={!google}
      action={
        <button
          type="button"
          aria-label={google ? '구글 연결 끊기' : '구글 연결'}
          onClick={google ? onUnlink : onLink}
          className={ACCOUNT_BTN_SECONDARY}
        >
          {google ? '연결 끊기' : '연결'}
        </button>
      }
    />
  )
}

/** 구글에 다녀온 결과. 새로고침하면 다시 나오지 않게 주소에서는 바로 지운다 */
function useGoogleLinkOutcome(): GoogleLinkOutcome | null {
  const [params, setParams] = useSearchParams()
  const outcome = params.get('google')

  useEffect(() => {
    if (outcome !== null) setParams({}, { replace: true })
  }, [outcome, setParams])

  return outcome === 'linked' || outcome === 'used' || outcome === 'failed' ? outcome : null
}
