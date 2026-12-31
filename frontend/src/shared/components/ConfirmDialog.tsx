import { useEffect, useRef } from 'react'
import { AppIcon } from './AppIcon'

interface ConfirmDialogProps {
  open: boolean
  title: string
  message: string
  confirmLabel?: string
  cancelLabel?: string
  variant?: 'danger' | 'default'
  onConfirm: () => void
  onCancel: () => void
}

export function ConfirmDialog({
  open,
  title,
  message,
  confirmLabel = '확인',
  cancelLabel = '취소',
  variant = 'default',
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  if (!open) return null

  const confirmStyles = variant === 'danger'
    ? 'bg-red-600 text-white hover:bg-red-700'
    : 'bg-brand text-white hover:bg-brand-hover dark:bg-brand-dark dark:text-page-dark dark:hover:bg-brand-dark-hover'

  return (
    <dialog
      ref={dialogRef}
      onClose={onCancel}
      className="fixed inset-0 z-50 m-auto w-[calc(100%-2rem)] max-w-sm rounded-xl border border-stone-200 bg-white p-0 shadow-2xl backdrop:bg-black/50 dark:border-stone-700 dark:bg-surface-dark"
    >
      <div className="p-6">
        <div className="mb-1 flex items-center gap-2">
          <AppIcon size={22} />
          <h3 className="text-lg font-semibold text-stone-900 dark:text-stone-100">{title}</h3>
        </div>
        <p className="mt-2 text-sm text-stone-600 dark:text-stone-400">{message}</p>
        <div className="mt-6 flex justify-end gap-3">
          <button
            onClick={onCancel}
            className="rounded-lg border border-stone-300 px-4 py-2 text-sm font-medium text-stone-700 hover:bg-stone-100 dark:border-stone-600 dark:text-stone-300 dark:hover:bg-white/[0.06]"
          >
            {cancelLabel}
          </button>
          <button
            onClick={onConfirm}
            className={`rounded-lg px-4 py-2 text-sm font-medium ${confirmStyles}`}
          >
            {confirmLabel}
          </button>
        </div>
      </div>
    </dialog>
  )
}
