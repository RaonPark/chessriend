import type { ReactNode } from 'react'

/** 로그인·가입·비밀번호 화면의 가운데 카드. 시안 docs/mockups/login-ui.html A안 */
export function AuthCard({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="mx-auto max-w-[400px] py-4 sm:py-14">
      <div className="space-y-5 rounded-lg bg-white p-6 ring-1 ring-stone-200 sm:p-8 dark:bg-surface-dark dark:ring-stone-800">
        <h1 className="text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">{title}</h1>
        {children}
      </div>
    </div>
  )
}
