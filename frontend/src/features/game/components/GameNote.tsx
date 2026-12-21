import { useRef, useState } from 'react'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { TrashIcon } from '@/shared/components/TrashIcon'
import { useConfirm } from '@/shared/hooks/useConfirm'
import { useUpdateGameNote } from '../api/mutations'

const MAX_MEMO = 2000

interface GameNoteProps {
  gameId: string
  nickname: string | null | undefined
  memo: string | null | undefined
}

/** 복기 패널 머리의 게임 이름(애칭) — 표시만. 이름 변경은 게임 목록에서 우클릭 → "게임 이름 변경" */
export function GameNicknameHeader({ nickname }: { nickname: string | null | undefined }) {
  if (!nickname) return null
  return <h1 className="truncate text-[14px] font-bold text-stone-900 dark:text-stone-50">{nickname}</h1>
}

/** "경기 정보" 탭의 게임 메모 (보기 ↔ 수정). 애칭은 기존 값을 함께 보낸다. */
export function GameMemoSection({ gameId, nickname, memo }: GameNoteProps) {
  const [editing, setEditing] = useState(false)
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const update = useUpdateGameNote(gameId)
  const { confirm, dialogProps } = useConfirm()

  async function save() {
    await update.mutateAsync({ nickname: nickname ?? null, memo: textareaRef.current?.value ?? '' })
    setEditing(false)
  }

  // 메모만 지우고 애칭은 기존 값 유지 (백엔드는 null = 메모 없음)
  async function remove() {
    const ok = await confirm({
      title: '메모 삭제',
      message: '게임 메모를 삭제할까요?',
      confirmLabel: '삭제',
      variant: 'danger',
    })
    if (!ok) return
    await update.mutateAsync({ nickname: nickname ?? null, memo: null })
  }

  return (
    <section className="rounded-lg p-3 ring-1 ring-stone-200 dark:ring-stone-800">
      <div className="mb-2 flex items-center justify-between">
        <h3 className="text-[13px] font-bold text-stone-800 dark:text-stone-100">게임 메모</h3>
        {memo && !editing && (
          <div className="flex items-center gap-0.5">
            <button
              type="button"
              aria-label="메모 수정"
              onClick={() => setEditing(true)}
              className="rounded-md px-1.5 text-sm text-stone-500 hover:bg-stone-100 dark:text-stone-400 dark:hover:bg-white/[0.06]"
            >
              ✎
            </button>
            <button
              type="button"
              aria-label="메모 삭제"
              title="메모 삭제"
              onClick={() => void remove()}
              disabled={update.isPending}
              className="rounded-md p-1 text-stone-400 hover:bg-red-50 hover:text-red-600 disabled:opacity-50 dark:text-stone-500 dark:hover:bg-red-950/30 dark:hover:text-red-400"
            >
              <TrashIcon />
            </button>
          </div>
        )}
      </div>

      {editing ? (
        <div className="space-y-2">
          <textarea
            ref={textareaRef}
            aria-label="게임 메모"
            autoFocus
            rows={4}
            maxLength={MAX_MEMO}
            defaultValue={memo ?? ''}
            placeholder="이 게임에서 기억하고 싶은 것 — 흐름, 배운 점, 다음에 시도할 것"
            onKeyDown={(e) => {
              if (e.nativeEvent.isComposing) return
              if (e.key === 'Escape') setEditing(false)
              if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) void save()
            }}
            className="block w-full resize-y rounded-md border border-stone-300 bg-white px-2.5 py-2 text-[13px] text-stone-900 placeholder:text-stone-400 focus:border-brand focus:outline-none dark:border-stone-700 dark:bg-page-dark dark:text-stone-100 dark:focus:border-brand-dark"
          />
          <div className="flex items-center justify-between">
            <span className="text-[11px] text-stone-400 dark:text-stone-500">Ctrl+Enter 저장 · Esc 취소</span>
            <div className="flex gap-1.5">
              <button
                type="button"
                onClick={() => setEditing(false)}
                className="h-7 rounded-md px-2.5 text-[12px] font-semibold text-stone-600 hover:bg-stone-100 dark:text-stone-300 dark:hover:bg-white/[0.06]"
              >
                취소
              </button>
              <button
                type="button"
                onClick={() => void save()}
                disabled={update.isPending}
                className="h-7 rounded-md bg-brand px-3 text-[12px] font-bold text-white hover:bg-brand-hover disabled:opacity-50 dark:bg-brand-dark dark:text-page-dark dark:hover:bg-brand-dark-hover"
              >
                {update.isPending ? '저장 중...' : '저장'}
              </button>
            </div>
          </div>
        </div>
      ) : memo ? (
        <p className="whitespace-pre-wrap text-[13px] text-stone-900 dark:text-white">{memo}</p>
      ) : (
        <button
          type="button"
          onClick={() => setEditing(true)}
          className="w-full rounded-md border border-dashed border-stone-300 px-2.5 py-2 text-left text-[13px] text-stone-400 hover:border-stone-400 dark:border-stone-700 dark:text-stone-500 dark:hover:border-stone-500"
        >
          게임 메모 추가
        </button>
      )}
      <ConfirmDialog {...dialogProps} />
    </section>
  )
}
