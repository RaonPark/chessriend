import { useEffect, useId, useRef } from 'react'
import { useSettingsStore } from '../stores/settingsStore'
import type { ThemePreference } from '../utils/theme'

interface SettingsDialogProps {
  open: boolean
  onClose: () => void
}

/**
 * 설정 다이얼로그 — 페이지를 떠나지 않고(복기 중에도) 열 수 있도록 헤더에서 띄운다.
 * 토글은 즉시 적용·저장되므로 별도 저장 버튼이 없다. Esc / 바깥 클릭 / ✕ 로 닫힘.
 */
export function SettingsDialog({ open, onClose }: SettingsDialogProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  if (!open) return null

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      onClose={onClose}
      // 바깥(backdrop) 클릭 시 닫기 — backdrop 클릭은 dialog 자신이 target
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose()
      }}
      className="fixed inset-0 z-50 m-auto w-full max-w-md rounded-xl border border-stone-200 bg-stone-50 p-0 shadow-2xl backdrop:bg-black/50 dark:border-stone-700 dark:bg-page-dark"
    >
      <div className="p-6">
        <div className="mb-5 flex items-center justify-between">
          <h2 id={titleId} className="text-lg font-extrabold text-stone-900 dark:text-stone-50">
            설정
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="설정 닫기"
            className="rounded-md px-2 py-1 text-stone-500 transition hover:bg-stone-200/70 hover:text-stone-800 dark:text-stone-400 dark:hover:bg-white/10 dark:hover:text-stone-100"
          >
            &#10005;
          </button>
        </div>
        <SettingsPanel />
      </div>
    </dialog>
  )
}

function SettingsPanel() {
  const showBestMoveArrow = useSettingsStore((s) => s.showBestMoveArrow)
  const setShowBestMoveArrow = useSettingsStore((s) => s.setShowBestMoveArrow)
  const showMoveFeedback = useSettingsStore((s) => s.showMoveFeedback)
  const setShowMoveFeedback = useSettingsStore((s) => s.setShowMoveFeedback)
  const theme = useSettingsStore((s) => s.theme)
  const setTheme = useSettingsStore((s) => s.setTheme)

  return (
    <div className="space-y-3">
      <section className="rounded-lg bg-white p-4 ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800">
        <h3 className="mb-3 text-[12px] font-bold text-stone-400 dark:text-stone-500">화면</h3>
        <div className="flex items-center justify-between gap-4">
          <p className="text-[13px] font-bold text-stone-800 dark:text-stone-100">테마</p>
          <div role="radiogroup" aria-label="테마" className="flex gap-0.5 rounded-md bg-stone-100 p-0.5 dark:bg-white/[0.06]">
            {THEME_OPTIONS.map((option) => (
              <button
                key={option.value}
                type="button"
                role="radio"
                aria-checked={theme === option.value}
                onClick={() => setTheme(option.value)}
                className={`rounded-[5px] px-3 py-1 text-[12px] transition ${
                  theme === option.value
                    ? 'bg-white font-bold text-stone-900 shadow-sm dark:bg-stone-700 dark:text-white'
                    : 'text-stone-600 hover:text-stone-900 dark:text-stone-300 dark:hover:text-white'
                }`}
              >
                {option.label}
              </button>
            ))}
          </div>
        </div>
      </section>
      <section className="rounded-lg bg-white p-4 ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800">
        <h3 className="mb-3 text-[12px] font-bold text-stone-400 dark:text-stone-500">보드</h3>
        <ToggleRow
          label="엔진 최선수 화살표"
          description="Stockfish가 찾은 현재 포지션의 최선수를 보드에 파란 화살표로 표시합니다."
          checked={showBestMoveArrow}
          onChange={setShowBestMoveArrow}
        />
        <div className="my-3 border-t border-stone-100 dark:border-stone-800" />
        <ToggleRow
          label="수 피드백"
          description="복기할 때 분류된 수(!! ! ?? ? ?!)와 흥미로운 수(!?)의 도착 칸에 기호를 표시합니다."
          checked={showMoveFeedback}
          onChange={setShowMoveFeedback}
        />
      </section>
    </div>
  )
}

const THEME_OPTIONS: { value: ThemePreference; label: string }[] = [
  { value: 'system', label: '시스템' },
  { value: 'light', label: '라이트' },
  { value: 'dark', label: '다크' },
]

interface ToggleRowProps {
  label: string
  description: string
  checked: boolean
  onChange: (value: boolean) => void
}

function ToggleRow({ label, description, checked, onChange }: ToggleRowProps) {
  return (
    <div className="flex items-center justify-between gap-4">
      <div>
        <p className="text-[13px] font-bold text-stone-800 dark:text-stone-100">{label}</p>
        <p className="mt-0.5 text-[12px] leading-5 text-stone-500 dark:text-stone-400">{description}</p>
      </div>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={label}
        onClick={() => onChange(!checked)}
        className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition ${
          checked ? 'bg-brand dark:bg-brand-dark' : 'bg-stone-300 dark:bg-stone-600'
        }`}
      >
        <span
          className={`inline-block h-5 w-5 rounded-full bg-white shadow transition ${
            checked ? 'translate-x-5' : 'translate-x-0.5'
          }`}
        />
      </button>
    </div>
  )
}
