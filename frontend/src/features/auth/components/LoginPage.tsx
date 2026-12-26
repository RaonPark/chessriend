import { useSearchParams } from 'react-router-dom'
import { GOOGLE_LOGIN_URL } from '../api/authApi'
import { GoogleLogo } from './GoogleLogo'

/** 로그인 페이지. 시안 docs/mockups/login-ui.html A안 */
export function LoginPage() {
  const [params] = useSearchParams()
  // 백엔드 SocialLoginHandler.FAILURE_PATH 와 짝
  const failed = params.get('error') === 'google'

  return (
    <div className="mx-auto max-w-[400px] py-4 sm:py-14">
      <div className="space-y-5 rounded-lg bg-white p-6 ring-1 ring-stone-200 sm:p-8 dark:bg-surface-dark dark:ring-stone-800">
        <h1 className="text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">로그인</h1>
        {failed && (
          <p role="alert" className="rounded-md bg-loss/[0.08] px-3 py-2.5 text-[13px] font-semibold text-loss dark:bg-loss-dark/[0.12] dark:text-loss-dark">
            구글 로그인에 실패했습니다. 다시 시도해 주세요.
          </p>
        )}
        {/* 색은 구글 로그인 버튼 디자인 지침 값 (라이트/다크) */}
        <a
          href={GOOGLE_LOGIN_URL}
          className="flex h-11 w-full items-center justify-center gap-2.5 rounded-md border border-[#747775] bg-white text-[14px] font-semibold text-[#1f1f1f] transition hover:bg-stone-50 dark:border-[#8e918f] dark:bg-[#131314] dark:text-[#e3e3e3] dark:hover:bg-white/[0.06]"
        >
          <GoogleLogo />
          Google로 로그인
        </a>
      </div>
    </div>
  )
}
