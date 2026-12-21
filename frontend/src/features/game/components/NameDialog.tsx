import { useEffect, useId, useRef, useState } from 'react'
import { ApiError } from '@/shared/api/apiClient'

interface NameDialogProps {
  open: boolean
  title: string
  confirmLabel: string
  initialName?: string
  /** 입력칸 이름 (기본: 폴더 이름) */
  fieldLabel?: string
  maxLength?: number
  /** 입력칸 아래 안내 문구 */
  hint?: string
  placeholder?: string
  /** 빈 값 저장 허용 (예: 게임 이름 지우기) */
  allowEmpty?: boolean
  /** 409 응답일 때 안내 */
  conflictMessage?: string
  /** 선택한 게임 수. 1 이상이면 "선택한 게임 N개를 이 폴더에 넣기" 체크 표시 */
  selectedGameCount?: number
  isPending?: boolean
  /** 실패하면 reject — 409면 이름 중복 안내 */
  onSubmit: (name: string, includeSelected: boolean) => Promise<unknown>
  onClose: () => void
}

/** 이름 입력 다이얼로그 (새 폴더 / 폴더 이름 변경 / 게임 이름 변경 공용) */
export function NameDialog({ open, ...rest }: NameDialogProps) {
  // 열 때마다 입력값을 초기화하도록 내용 부분을 새로 마운트
  return open ? <NameDialogContent {...rest} /> : null
}

function NameDialogContent({
  title,
  confirmLabel,
  initialName = '',
  fieldLabel = '폴더 이름',
  maxLength = 30,
  hint = `최대 ${maxLength}자 · 같은 이름의 폴더는 만들 수 없습니다`,
  placeholder,
  allowEmpty = false,
  conflictMessage = '같은 이름의 폴더가 이미 있습니다.',
  selectedGameCount = 0,
  isPending,
  onSubmit,
  onClose,
}: Omit<NameDialogProps, 'open'>) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const inputId = useId()
  const [name, setName] = useState(initialName)
  const [includeSelected, setIncludeSelected] = useState(selectedGameCount > 0)
  const [error, setError] = useState<string | null>(null)
  const trimmed = name.trim()

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) dialog.showModal()
  }, [])

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    if (!trimmed && !allowEmpty) return
    try {
      await onSubmit(trimmed, includeSelected)
      onClose()
    } catch (err) {
      setError(err instanceof ApiError && err.status === 409 ? conflictMessage : '저장하지 못했습니다. 잠시 후 다시 시도해 주세요.')
    }
  }

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      onClose={onClose}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose()
      }}
      className="fixed inset-0 z-50 m-auto w-full max-w-sm rounded-xl border border-stone-200 bg-white p-0 shadow-2xl backdrop:bg-black/50 dark:border-stone-700 dark:bg-surface-dark"
    >
      <form onSubmit={handleSubmit} className="space-y-4 p-6">
        <h2 id={titleId} className="text-lg font-semibold text-stone-900 dark:text-stone-100">{title}</h2>

        <div className="space-y-1.5">
          <label htmlFor={inputId} className="block text-xs font-medium text-stone-500 dark:text-stone-400">
            {fieldLabel}
          </label>
          <input
            id={inputId}
            autoFocus
            value={name}
            maxLength={maxLength}
            placeholder={placeholder}
            onChange={(e) => {
              setName(e.target.value)
              setError(null)
            }}
            className="w-full rounded-lg border border-stone-300 bg-white px-3 py-2 text-sm text-stone-900 focus:border-board-dark focus:outline-none focus:ring-1 focus:ring-board-dark dark:border-stone-600 dark:bg-page-dark dark:text-stone-100"
          />
          {error ? (
            <p role="alert" className="text-xs text-red-600 dark:text-red-400">{error}</p>
          ) : (
            <p className="text-[11px] text-stone-400 dark:text-stone-500">{hint}</p>
          )}
        </div>

        {selectedGameCount > 0 && (
          <label className="flex items-center gap-2 text-sm text-stone-700 dark:text-stone-300">
            <input
              type="checkbox"
              checked={includeSelected}
              onChange={(e) => setIncludeSelected(e.target.checked)}
              className="h-4 w-4 rounded border-stone-300 accent-brand"
            />
            선택한 게임 {selectedGameCount}개를 이 폴더에 넣기
          </label>
        )}

        <div className="flex justify-end gap-2">
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg border border-stone-300 px-4 py-2 text-sm font-medium text-stone-700 hover:bg-stone-100 dark:border-stone-600 dark:text-stone-300 dark:hover:bg-white/[0.06]"
          >
            취소
          </button>
          <button
            type="submit"
            disabled={(!trimmed && !allowEmpty) || isPending}
            className="rounded-lg bg-brand px-4 py-2 text-sm font-medium text-white hover:bg-brand-hover disabled:opacity-40 dark:bg-brand-dark dark:text-page-dark dark:hover:bg-brand-dark-hover"
          >
            {isPending ? '저장 중...' : confirmLabel}
          </button>
        </div>
      </form>
    </dialog>
  )
}
