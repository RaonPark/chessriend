import { useState } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom'
import { AccountMenu, useMe } from '@/features/auth'
import { CurrentVersionLink, PatchNoteNewBadge } from '@/features/patchnote'
import { SettingsDialog } from '@/features/settings/components/SettingsDialog'
import { useThemeSync } from '@/features/settings/hooks/useThemeSync'
import { Icon } from '@/shared/components/Icon'
import { BTN_SECONDARY } from '@/shared/styles/buttonStyles'

const NAV_ITEMS = [
  { to: '/games', label: '내 게임' },
  { to: '/puzzles', label: '퍼즐' },
  { to: '/import', label: '가져오기' },
  { to: '/patch-notes', label: '패치 노트' },
]

/**
 * 앱 틀: 머리글(로고·메뉴·설정·계정) · 본문 · 꼬리말. 시안 docs/mockups/home-ui.html, 로그인 전은 open-page-ui.html B안.
 * 메뉴는 로그인하지 않아도 모두 보이고, 로그인이 필요한 화면을 누르면 RequireAuth가 로그인 페이지로 보낸다
 */
export function Layout() {
  useThemeSync()
  // 설정은 페이지 이동 없이 다이얼로그로 (복기 중에도 보드 상태 유지)
  const [settingsOpen, setSettingsOpen] = useState(false)
  const { data: me } = useMe()
  const { pathname } = useLocation()
  // me가 undefined면 아직 확인 중이라 로그인 버튼도 계정 버튼도 띄우지 않는다
  const showLogin = me === null && pathname !== '/login'
  const onOpenPage = me === null && pathname === '/'

  return (
    <div className="min-h-screen bg-stone-100 text-stone-900 dark:bg-page-dark dark:text-stone-100">
      <header className="border-b border-stone-200 bg-white dark:border-stone-800 dark:bg-header-dark">
        <div className="mx-auto flex h-14 max-w-[1240px] items-center gap-5 px-4 sm:gap-9 sm:px-6">
          <Link to="/" className="flex shrink-0 items-center gap-2 text-[20px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">
            <span aria-hidden className="text-[24px] leading-none text-brand dark:text-brand-dark">
              &#9822;
            </span>
            {/* 좁은 화면에서는 말 모양만 — 이름은 읽기 도구용으로 남긴다 */}
            <span className="sr-only sm:not-sr-only">Chessriend</span>
          </Link>
          <nav className="flex h-full min-w-0 gap-4 overflow-x-auto text-[14px] [scrollbar-width:none] sm:gap-6">
            {NAV_ITEMS.map(({ to, label }) => (
              <NavLink
                key={to}
                to={to}
                className={({ isActive }) =>
                  `flex h-full shrink-0 items-center gap-1 whitespace-nowrap border-b-2 transition ${
                    isActive
                      ? 'border-brand font-semibold text-stone-900 dark:border-brand-dark dark:text-white'
                      : 'border-transparent text-stone-500 hover:text-stone-900 dark:text-stone-400 dark:hover:text-white'
                  }`
                }
              >
                {label}
                {to === '/patch-notes' && <PatchNoteNewBadge />}
              </NavLink>
            ))}
          </nav>
          <div className="ml-auto flex shrink-0 items-center gap-2">
            {showLogin && (
              <Link to="/login" className={`${BTN_SECONDARY} h-8 whitespace-nowrap px-3`}>
                로그인
              </Link>
            )}
            {/* 로그인 버튼이 있는 좁은 화면에서는 메뉴 자리를 남기려고 설정을 숨긴다 */}
            <button
              type="button"
              aria-label="설정"
              title="설정"
              onClick={() => setSettingsOpen(true)}
              className={`rounded p-1.5 text-stone-500 transition hover:bg-stone-100 hover:text-stone-900 dark:text-stone-400 dark:hover:bg-white/[0.06] dark:hover:text-white ${showLogin ? 'hidden sm:block' : ''}`}
            >
              <Icon name="sliders" className="h-5 w-5" />
            </button>
            {me && <AccountMenu user={me} />}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-[1240px] px-6 py-6">
        <Outlet />
      </main>

      <SettingsDialog open={settingsOpen} onClose={() => setSettingsOpen(false)} />

      <footer className="py-8 text-center text-[12px] text-stone-400 dark:text-stone-500">
        Chessriend <CurrentVersionLink />
        {/* 오픈페이지는 같은 문장이 제목이라 뺀다 */}
        {!onOpenPage && <> &mdash; 내 게임이니까 더 애정을 가질 수 있게</>}
      </footer>
    </div>
  )
}
