import { useRef, useState } from 'react'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { TrashIcon } from '@/shared/components/TrashIcon'
import { useConfirm } from '@/shared/hooks/useConfirm'
import { useBoardStore, selectHasUnsavedVariationMoves, selectCanMarkInteresting, selectIsCurrentInteresting } from '../stores/boardStore'
import { formatNumberedMove, variationMovePly } from '../utils/moveNumber'
import { INTERESTING_MARK, MOVE_SYMBOLS } from '../utils/moveSymbols'
import { formatEvalScore } from '../utils/evalGraph'
import { BTN_PRIMARY } from '@/shared/styles/buttonStyles'

interface CommentPanelProps {
  onPersist?: () => void
  isPersisting?: boolean
}

export function CommentPanel({ onPersist, isPersisting }: CommentPanelProps = {}) {
  const currentIndex = useBoardStore((s) => s.currentIndex)
  const mainlineMoves = useBoardStore((s) => s.mainlineMoves)
  const isInVariation = useBoardStore((s) => s.isInVariation)
  const variationIndex = useBoardStore((s) => s.variationIndex)
  const variationMoves = useBoardStore((s) => s.variationMoves)
  const activeVariationIndex = useBoardStore((s) => s.activeVariationIndex)
  const variationStartIndex = useBoardStore((s) => s.variationStartIndex)
  const moveComments = useBoardStore((s) => s.moveComments)
  const savedVariations = useBoardStore((s) => s.savedVariations)
  const setMoveComment = useBoardStore((s) => s.setMoveComment)
  const setVariationMoveComment = useBoardStore((s) => s.setVariationMoveComment)
  const saveCurrentVariation = useBoardStore((s) => s.saveCurrentVariation)
  // 새 변형선이거나 저장된 변형선을 이어 둔 경우: 메모를 저장하면 변형선도 함께 저장
  const hasUnsavedVariationMoves = useBoardStore(selectHasUnsavedVariationMoves)
  const analysis = useBoardStore((s) => s.analysis)
  const canMarkInteresting = useBoardStore(selectCanMarkInteresting)
  const isInteresting = useBoardStore(selectIsCurrentInteresting)
  const toggleInterestingMove = useBoardStore((s) => s.toggleInterestingMove)
  const classificationByMove = useBoardStore((s) => s.classificationByMove)
  const { confirm, dialogProps } = useConfirm()

  // 편집 상태는 편집을 시작한 포지션 키와 묶어서 보관 → 수가 바뀌면 자동으로 편집 종료
  const [editingKey, setEditingKey] = useState<string | null>(null)
  // 입력칸은 비제어(uncontrolled): 입력 중 React가 값을 다시 쓰지 않아야 한글 조합(IME)이 끊기지 않는다.
  // (엔진 평가 등으로 리렌더가 잦음) 저장할 때 ref로 최종 값을 읽는다.
  const textareaRef = useRef<HTMLTextAreaElement>(null)

  // 현재 수의 메모와 라벨 결정
  const isInSavedVariation = isInVariation && activeVariationIndex >= 0
  // 아직 저장 안 한 변형선: 메모를 저장하면 변형선도 함께 저장한다
  const isInDraftVariation = isInVariation && activeVariationIndex < 0
  let savedComment = ''
  let moveLabel = ''
  let canComment = false
  const variationMoveLabel = () =>
    formatNumberedMove(variationMovePly(variationStartIndex, variationIndex), variationMoves[variationIndex])

  if (isInSavedVariation && variationIndex >= 0) {
    // 저장된 변형선 수의 메모
    const variation = savedVariations[activeVariationIndex]
    savedComment = variation?.moveComments?.[String(variationIndex)] ?? ''
    moveLabel = `변형선 · ${variationMoveLabel()}`
    canComment = true
  } else if (isInDraftVariation && variationIndex >= 0) {
    moveLabel = `새 변형선 · ${variationMoveLabel()}`
    canComment = true
  } else if (!isInVariation && currentIndex >= 0) {
    // 메인라인 수의 메모
    savedComment = moveComments[String(currentIndex)] ?? ''
    const move = mainlineMoves[currentIndex]
    moveLabel = `${move.number}${move.color === 'BLACK' ? '...' : '.'} ${move.san}`
    canComment = true
  }

  const positionKey = `${isInVariation ? `v${activeVariationIndex}:${variationIndex}` : currentIndex}`
  const isEditing = editingKey === positionKey

  if (!analysis) {
    return (
      <div className="shrink-0 border-t border-stone-200 px-3.5 py-3 dark:border-stone-800">
        <p className="text-[12px] text-stone-500 dark:text-stone-400">게임 분석 이후 메모를 작성할 수 있습니다.</p>
      </div>
    )
  }

  if (!canComment) return null

  function handleSave() {
    const draft = textareaRef.current?.value ?? savedComment
    if (hasUnsavedVariationMoves) {
      // 빈 메모로 변형선만 저장되는 일이 없도록
      if (!draft.trim()) {
        setEditingKey(null)
        return
      }
      saveCurrentVariation()
      setVariationMoveComment(variationIndex, draft)
    } else if (isInSavedVariation) {
      setVariationMoveComment(variationIndex, draft)
    } else {
      setMoveComment(currentIndex, draft)
    }
    setEditingKey(null)
    onPersist?.()
  }

  // 메모 저장과 같은 규칙: 저장 전 변형선이면 변형선도 함께 저장되고, 바로 서버에 반영
  function handleToggleInteresting() {
    toggleInterestingMove()
    onPersist?.()
  }

  // 저장된 메모만 지울 수 있다 (메인라인·저장된 변형선). 확인 후 바로 서버에 반영
  async function handleDelete() {
    // 확인 창이 떠 있는 동안 수가 바뀌어도 누른 시점의 수를 지운다
    const target = isInSavedVariation ? { variation: true, index: variationIndex } : { variation: false, index: currentIndex }
    const ok = await confirm({
      title: '메모 삭제',
      message: '이 수의 메모를 삭제할까요?',
      confirmLabel: '삭제',
      variant: 'danger',
    })
    if (!ok) return
    if (target.variation) setVariationMoveComment(target.index, '')
    else setMoveComment(target.index, '')
    setEditingKey(null)
    onPersist?.()
  }

  function handleCancel() {
    setEditingKey(null)
  }

  function handleKeyDown(e: React.KeyboardEvent<HTMLTextAreaElement>) {
    // 보드 단축키(방향키·Esc 등)로 새지 않게
    e.stopPropagation()
    // 한글 조합 중에 누른 키는 입력기에 맡김 — 여기서 저장/취소하면 마지막 글자가 빠지거나 조합이 깨짐
    if (e.nativeEvent.isComposing) return
    if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
      e.preventDefault()
      handleSave()
    }
    if (e.key === 'Escape') {
      e.preventDefault()
      handleCancel()
    }
  }

  // 이 수의 엔진 분류와 평가 변화 (메인라인의 분류된 수만)
  const classification = !isInVariation && currentIndex >= 0 ? classificationByMove[currentIndex] : undefined
  const evaluation = classification ? analysis.evaluations.find((ev) => ev.moveIndex === currentIndex) : undefined

  // 저장된 변형선 = emerald, 저장 전 변형선 = indigo, 메인라인 = stone (ui.md 시맨틱 색)
  const theme = isInSavedVariation
    ? {
        bg: 'bg-emerald-50/60 dark:bg-emerald-950/20',
        label: 'text-emerald-700 dark:text-emerald-300',
        accent: 'text-emerald-600 dark:text-emerald-400',
      }
    : isInDraftVariation
      ? {
          bg: 'bg-indigo-50/60 dark:bg-indigo-950/20',
          label: 'text-indigo-700 dark:text-indigo-300',
          accent: 'text-indigo-500 dark:text-indigo-400',
        }
      : {
          bg: '',
          label: 'text-stone-900 dark:text-stone-50',
          accent: 'text-stone-500 dark:text-stone-400',
        }

  return (
    <div className={`shrink-0 border-t border-stone-200 p-3 dark:border-stone-800 ${theme.bg}`}>
      <div className="mb-2 flex min-h-6 flex-wrap items-center gap-x-2 gap-y-1">
        <span className={`text-[13px] font-bold ${theme.label}`}>
          {moveLabel}
        </span>
        {classification && (
          <span
            data-testid="move-feedback-label"
            className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[12px] font-bold text-white ${MOVE_SYMBOLS[classification].badgeClassName}`}
          >
            <i className="font-extrabold">{MOVE_SYMBOLS[classification].symbol}</i>
            {MOVE_SYMBOLS[classification].koLabel}
          </span>
        )}
        {evaluation && (
          <span className="text-[12px] tabular-nums text-stone-500 dark:text-stone-400" title="이 수를 두기 전 → 둔 뒤 평가 (백 기준)">
            평가 {formatEvalScore(evaluation.evalBefore)} → {formatEvalScore(evaluation.evalAfter)}
          </span>
        )}
        {savedComment && !isEditing && (
          <span className={`text-[11px] ${theme.accent}`}>메모 있음</span>
        )}
        {hasUnsavedVariationMoves && (
          <span className={`text-[11px] ${theme.accent}`}>메모를 저장하면 변형선도 함께 저장됩니다</span>
        )}
        {canMarkInteresting && (
          <button
            type="button"
            onClick={handleToggleInteresting}
            disabled={isPersisting}
            aria-pressed={isInteresting}
            title={isInteresting ? `${INTERESTING_MARK.label} 표시 해제` : `${INTERESTING_MARK.label}(!?)로 표시`}
            className={`ml-auto inline-flex shrink-0 items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-semibold transition disabled:opacity-50 ${
              isInteresting
                ? 'border-fuchsia-600 bg-fuchsia-600 text-white hover:bg-fuchsia-700 dark:border-fuchsia-500 dark:bg-fuchsia-600 dark:hover:bg-fuchsia-500'
                : 'border-dashed border-fuchsia-300 text-fuchsia-600 hover:bg-fuchsia-50 dark:border-fuchsia-800 dark:text-fuchsia-400 dark:hover:bg-fuchsia-950/40'
            }`}
          >
            <b className="font-bold">{INTERESTING_MARK.symbol}</b>
            {INTERESTING_MARK.label}
          </button>
        )}
      </div>

      {isEditing ? (
        <div className="space-y-2">
          <textarea
            ref={textareaRef}
            defaultValue={savedComment}
            onKeyDown={handleKeyDown}
            placeholder="이 수에 대한 메모를 작성하세요..."
            aria-label={`${moveLabel} 메모`}
            rows={3}
            autoFocus
            className="block w-full resize-none rounded-md border border-stone-300 bg-white px-2.5 py-1.5 text-[13px] text-stone-900 placeholder:text-stone-400 focus:border-brand focus:outline-none dark:border-stone-700 dark:bg-page-dark dark:text-stone-100 dark:placeholder:text-stone-500 dark:focus:border-brand-dark"
          />
          <div className="flex items-center justify-between">
            <span className="text-[11px] text-stone-400 dark:text-stone-500">
              Ctrl+Enter 저장 · Esc 취소
            </span>
            <div className="flex gap-1.5">
              <button
                onClick={handleCancel}
                className="h-7 rounded-md px-2.5 text-[12px] font-semibold text-stone-600 hover:bg-stone-100 dark:text-stone-300 dark:hover:bg-white/[0.06]"
              >
                취소
              </button>
              <button
                onClick={handleSave}
                disabled={isPersisting}
                className={`${BTN_PRIMARY} h-7 !px-3 !py-0 !text-[12px]`}
              >
                {isPersisting ? '저장 중...' : '저장'}
              </button>
            </div>
          </div>
        </div>
      ) : (
        <div className="flex items-start gap-1.5">
          <button
            onClick={() => setEditingKey(positionKey)}
            className={`max-h-24 min-w-0 flex-1 overflow-y-auto whitespace-pre-wrap rounded-md border px-2.5 py-1.5 text-left text-[13px] transition hover:border-stone-400 dark:hover:border-stone-500 [scrollbar-width:thin] ${
              // 저장된 메모는 선명하게, 빈 상태 안내 문구만 흐리게
              savedComment
                ? 'border-stone-200 bg-white text-stone-900 dark:border-stone-700 dark:bg-transparent dark:text-white'
                : 'border-dashed border-stone-300 text-stone-400 dark:border-stone-700 dark:text-stone-500'
            }`}
          >
            {savedComment || '메모 추가...'}
          </button>
          {savedComment && (
            <button
              type="button"
              onClick={() => void handleDelete()}
              disabled={isPersisting}
              aria-label="메모 삭제"
              title="메모 삭제"
              className="shrink-0 rounded-md p-1.5 text-stone-400 transition hover:bg-red-50 hover:text-red-600 disabled:opacity-50 dark:text-stone-500 dark:hover:bg-red-950/30 dark:hover:text-red-400"
            >
              <TrashIcon />
            </button>
          )}
        </div>
      )}
      <ConfirmDialog {...dialogProps} />
    </div>
  )
}
