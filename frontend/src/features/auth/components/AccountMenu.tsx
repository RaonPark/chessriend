import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useLogout } from '../api/mutations'
import type { User } from '../types/user'

const MENU_ITEM =
  'block w-full px-4 py-2.5 text-left text-[14px] text-stone-700 transition hover:bg-stone-100 dark:text-stone-200 dark:hover:bg-white/[0.06]'

/** 상단 오른쪽 계정 버튼(이름 첫 글자)과 메뉴. Esc·바깥 클릭으로 닫힌다 */
export function AccountMenu({ user }: { user: User }) {
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)
  const logout = useLogout()

  useEffect(() => {
    if (!open) return
    const handlePointerDown = (e: MouseEvent) => {
      if (!ref.current?.contains(e.target as Node)) setOpen(false)
    }
    // capture에서 막는다 — 복기 화면의 Esc 단축키(변형선 나가기)가 함께 눌리지 않게
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      e.stopPropagation()
      setOpen(false)
    }
    document.addEventListener('mousedown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown, true)
    return () => {
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown, true)
    }
  }, [open])

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        aria-label="계정"
        aria-haspopup="menu"
        aria-expanded={open}
        title="계정"
        onClick={() => setOpen(!open)}
        className="flex h-8 w-8 items-center justify-center rounded-full bg-board-light text-[13px] font-bold text-board-ink transition hover:brightness-95 dark:bg-board-dark/40 dark:text-stone-50 dark:hover:brightness-110"
      >
        {[...user.nickname][0]?.toUpperCase()}
      </button>
      {open && (
        <div
          role="menu"
          className="absolute right-0 top-10 z-50 w-56 overflow-hidden rounded-lg bg-white shadow-lg ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-700"
        >
          <div className="border-b border-stone-200 px-4 py-3 dark:border-stone-700">
            <p className="truncate text-[14px] font-bold text-stone-900 dark:text-stone-50">{user.nickname}</p>
            <p className="truncate text-[13px] text-stone-600 dark:text-stone-300">{user.email}</p>
          </div>
          <Link to="/account" role="menuitem" onClick={() => setOpen(false)} className={MENU_ITEM}>
            계정
          </Link>
          <button
            type="button"
            role="menuitem"
            disabled={logout.isPending}
            onClick={() => logout.mutate()}
            className={`${MENU_ITEM} disabled:opacity-50`}
          >
            {logout.isPending ? '로그아웃 중...' : '로그아웃'}
          </button>
          {logout.isError && (
            <p role="alert" className="px-4 pb-3 text-[13px] font-semibold text-loss dark:text-loss-dark">
              로그아웃에 실패했습니다. 다시 시도해 주세요.
            </p>
          )}
        </div>
      )}
    </div>
  )
}
