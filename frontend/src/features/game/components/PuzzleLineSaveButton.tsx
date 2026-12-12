interface PuzzleLineSaveButtonProps {
  onSave: () => void
  isSaving: boolean
}

/**
 * 퍼즐 → 경기 보러 가기로 열었을 때, 실전에서 놓친 정답 수순을 넣은 저장 전 변형선을 한 번에 저장하는 버튼.
 * 변형선 저장과 서버 저장(Ctrl+S)을 함께 한다. 안내 글 없이 버튼만 둔다(2026-12-12 결정).
 */
export function PuzzleLineSaveButton({ onSave, isSaving }: PuzzleLineSaveButtonProps) {
  return (
    <button
      type="button"
      onClick={onSave}
      disabled={isSaving}
      className="mb-2 flex h-9 w-full items-center justify-center rounded-lg bg-emerald-600 text-sm font-semibold text-white transition hover:bg-emerald-700 disabled:opacity-50 dark:bg-emerald-700 dark:hover:bg-emerald-600"
    >
      {isSaving ? '저장 중...' : '변형선 저장'}
    </button>
  )
}
