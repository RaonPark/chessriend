import { useEffect, useRef } from 'react'
import { createPortal } from 'react-dom'

export interface ContextMenuAction {
  type?: 'action'
  label: string
  onSelect: () => void
  danger?: boolean
  /** 지정하면 체크 항목(menuitemcheckbox)으로 표시 */
  checked?: boolean
}

/** 메뉴 항목: 실행 항목 / 구분선 / 구역 제목 (구분선·제목은 방향키 이동에서 건너뜀) */
export type ContextMenuItem = ContextMenuAction | { type: 'separator' } | { type: 'heading'; label: string }

interface ContextMenuProps {
  /** 화면 좌표 (보통 contextmenu 이벤트의 clientX / clientY) */
  position: { x: number; y: number }
  items: ContextMenuItem[]
  onClose: () => void
  /** 메뉴 위쪽 제목 (예: "폴더에 추가") */
  title?: string
}

const MENU_WIDTH = 176

/** 우클릭 메뉴 (네이티브 브라우저 메뉴 대신). Esc · 바깥 클릭 · 스크롤 시 닫힘, ↑↓로 항목 이동 */
export function ContextMenu({ position, items, onClose, title }: ContextMenuProps) {
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    ref.current?.querySelector<HTMLButtonElement>('[role^="menuitem"]')?.focus()
  }, [])

  useEffect(() => {
    function handlePointerDown(e: MouseEvent) {
      if (!ref.current?.contains(e.target as Node)) onClose()
    }
    // capture 단계에서 먼저 받아 막음 → 보드 단축키(Esc = 변형선 나가기, 방향키 = 수 이동)가 같이 동작하지 않게
    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === 'Escape') {
        e.preventDefault()
        e.stopPropagation()
        onClose()
        return
      }
      if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
        e.preventDefault()
        e.stopPropagation()
        const menuItems = [...(ref.current?.querySelectorAll<HTMLButtonElement>('[role^="menuitem"]') ?? [])]
        const current = menuItems.indexOf(document.activeElement as HTMLButtonElement)
        const next = e.key === 'ArrowDown' ? current + 1 : current - 1
        menuItems[(next + menuItems.length) % menuItems.length]?.focus()
      }
    }
    document.addEventListener('mousedown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown, true)
    window.addEventListener('scroll', onClose, true)
    window.addEventListener('resize', onClose)
    return () => {
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown, true)
      window.removeEventListener('scroll', onClose, true)
      window.removeEventListener('resize', onClose)
    }
  }, [onClose])

  // 화면 오른쪽/아래로 넘치지 않게
  const left = Math.max(8, Math.min(position.x, window.innerWidth - MENU_WIDTH - 8))
  const top = Math.max(8, Math.min(position.y, window.innerHeight - items.length * 36 - 16))

  return createPortal(
    <div
      ref={ref}
      role="menu"
      style={{ left, top, width: MENU_WIDTH }}
      onContextMenu={(e) => e.preventDefault()}
      className="fixed z-50 rounded-lg border border-stone-200 bg-white py-1 shadow-lg dark:border-stone-700 dark:bg-surface-dark"
    >
      {title && <p className="px-3 pb-1 pt-1.5 text-[11px] font-semibold text-stone-500 dark:text-stone-400">{title}</p>}
      {items.map((item, index) => {
        if (item.type === 'separator') {
          return <div key={`sep-${index}`} role="separator" className="my-1 border-t border-stone-100 dark:border-stone-700" />
        }
        if (item.type === 'heading') {
          return (
            <p key={`heading-${index}`} className="px-3 pb-1 pt-1.5 text-[11px] font-semibold text-stone-500 dark:text-stone-400">
              {item.label}
            </p>
          )
        }
        return (
        <button
          key={item.label}
          type="button"
          role={item.checked === undefined ? 'menuitem' : 'menuitemcheckbox'}
          aria-checked={item.checked}
          onClick={() => {
            item.onSelect()
            onClose()
          }}
          className={`block w-full px-3 py-1.5 text-left text-sm outline-none transition ${
            item.danger
              ? 'text-red-600 hover:bg-red-50 focus:bg-red-50 dark:text-red-400 dark:hover:bg-red-950/40 dark:focus:bg-red-950/40'
              : 'text-stone-700 hover:bg-stone-100 focus:bg-stone-100 dark:text-stone-200 dark:hover:bg-white/[0.06] dark:focus:bg-white/[0.06]'
          }`}
        >
          {item.checked !== undefined && (
            <span
              aria-hidden
              className={`mr-2 inline-flex h-3.5 w-3.5 items-center justify-center rounded border align-[-2px] text-[10px] leading-none ${
                item.checked
                  ? 'border-brand bg-brand text-white dark:border-brand-dark dark:bg-brand-dark dark:text-page-dark'
                  : 'border-stone-300 dark:border-stone-500'
              }`}
            >
              {item.checked && '✓'}
            </span>
          )}
          {item.label}
        </button>
        )
      })}
    </div>,
    document.body,
  )
}
