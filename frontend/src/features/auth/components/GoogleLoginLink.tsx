import { GOOGLE_LOGIN_URL } from '../api/authApi'
import { GoogleLogo } from './GoogleLogo'

/** 구글 로그인 시작. 처음 온 사람은 이 버튼으로 가입까지 된다. 색은 구글 로그인 버튼 디자인 지침 값 (라이트/다크) */
export function GoogleLoginLink({ label }: { label: string }) {
  return (
    <a
      href={GOOGLE_LOGIN_URL}
      className="flex h-11 w-full items-center justify-center gap-2.5 rounded-md border border-[#747775] bg-white text-[14px] font-semibold text-[#1f1f1f] transition hover:bg-stone-50 dark:border-[#8e918f] dark:bg-[#131314] dark:text-[#e3e3e3] dark:hover:bg-white/[0.06]"
    >
      <GoogleLogo />
      {label}
    </a>
  )
}

/** 구글 버튼과 이메일 입력 사이의 「또는」 */
export function OrDivider() {
  return (
    <div className="flex items-center gap-3 text-[13px] text-stone-500 dark:text-stone-400">
      <span className="h-px flex-1 bg-stone-200 dark:bg-stone-800" />
      또는
      <span className="h-px flex-1 bg-stone-200 dark:bg-stone-800" />
    </div>
  )
}
