import { useEffect, useId, useRef, type ReactNode } from 'react'
import { AppIcon } from './AppIcon'

interface DialogFrameProps {
  title: string
  /** Esc로 닫을 때도 부른다 */
  onClose: () => void
  /** 되돌릴 수 없는 요청을 보내는 동안 Esc로 닫지 못하게 한다 */
  locked?: boolean
  children: ReactNode
}

/** 확인 창의 틀 — 앱 아이콘과 제목. 열려 있을 때만 그린다 */
export function DialogFrame({ title, onClose, locked = false, children }: DialogFrameProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) dialog.showModal()
  }, [])

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      onCancel={(event) => {
        if (locked) event.preventDefault()
      }}
      onClose={onClose}
      className="fixed inset-0 z-50 m-auto w-[calc(100%-2rem)] max-w-sm rounded-xl border border-stone-200 bg-white p-0 shadow-2xl backdrop:bg-black/50 dark:border-stone-700 dark:bg-surface-dark"
    >
      <div className="p-6">
        <div className="mb-1 flex items-center gap-2">
          <AppIcon size={22} />
          <h3 id={titleId} className="text-lg font-semibold text-stone-900 dark:text-stone-100">{title}</h3>
        </div>
        {children}
      </div>
    </dialog>
  )
}
