import { useState } from 'react'
import { BTN_PRIMARY } from '@/shared/styles/buttonStyles'
import { Icon } from '@/shared/components/Icon'
import { useCreateGameFromPgn } from '../api/mutations'
import type { GameResponse } from '../types/game'

const PLACEHOLDER = `[Event "Casual Game"]
[White "나"]
[Black "상대"]
[Result "1-0"]

1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1-0`

/** PGN 붙여넣기 폼. 만든 게임은 onCreated로 넘기고, 목록은 가져오기 화면 오른쪽 칸이 그린다 */
export function PgnImportForm({ onCreated }: { onCreated?: (game: GameResponse) => void }) {
  const [pgn, setPgn] = useState('')
  const mutation = useCreateGameFromPgn()

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    const trimmed = pgn.trim()
    if (!trimmed || mutation.isPending) return

    mutation.mutate(
      { pgn: trimmed },
      {
        onSuccess: (game) => {
          onCreated?.(game)
          setPgn('')
        },
      },
    )
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-3 p-6">
      <label htmlFor="pgn-input" className="block text-[13px] font-bold text-stone-800 dark:text-stone-100">
        PGN 기보
      </label>
      <textarea
        id="pgn-input"
        value={pgn}
        onChange={(e) => setPgn(e.target.value)}
        disabled={mutation.isPending}
        rows={12}
        placeholder={PLACEHOLDER}
        className="w-full resize-y rounded-md border border-stone-300 bg-white px-3 py-2.5 font-mono text-[13px] leading-6 text-stone-900 outline-none placeholder:text-stone-400 focus:border-brand focus:ring-2 focus:ring-brand/20 disabled:bg-stone-50 dark:border-stone-700 dark:bg-page-dark dark:text-stone-100 dark:placeholder:text-stone-500 dark:focus:border-brand-dark dark:focus:ring-brand-dark/20"
      />
      <p className="text-[12px] leading-5 text-stone-500 dark:text-stone-400">
        chess.com / lichess의 게임 PGN을 그대로 붙여넣으세요. 수순·코멘트·변형선을 함께 가져옵니다.{' '}
        <span className="text-stone-400 dark:text-stone-500">(표준 시작 포지션 게임 1개)</span>
      </p>

      {mutation.isError && (
        <p role="alert" className="flex items-start gap-2 text-[13px] text-loss dark:text-loss-dark">
          <Icon name="alert" className="mt-0.5 h-4 w-4 shrink-0" />
          {(mutation.error as Error).message || 'PGN을 가져오지 못했습니다.'}
        </p>
      )}

      <div className="border-t border-stone-200 pt-5 dark:border-stone-800">
        <button type="submit" disabled={!pgn.trim() || mutation.isPending} className={`${BTN_PRIMARY} px-5`}>
          {mutation.isPending ? '가져오는 중...' : '게임 가져오기'}
        </button>
      </div>
    </form>
  )
}
