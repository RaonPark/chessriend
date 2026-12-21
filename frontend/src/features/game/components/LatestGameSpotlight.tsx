import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Icon } from '@/shared/components/Icon'
import { useUpdateGameNote } from '../api/mutations'
import { CpMeter, ErrorCounts, GameMarks, KingIcon, MeChip, PlayersLine, ResultBoard } from './GameBadges'
import { GameRenameDialog } from './GameListItem'
import { TimeControlChip } from './TimeCategoryIcon'
import { getOwnerColor } from '../utils/outcome'
import { formatMonthDay } from '../utils/gameDisplay'
import { BTN_PRIMARY, ICON_BTN } from '@/shared/styles/buttonStyles'
import type { GameResponse } from '../types/game'

/**
 * "모든 게임" 맨 위의 가장 최근 게임: 큰 보드(밑의 띠 = 결과), 이름, 오프닝, 대국자,
 * 백·흑 cp loss와 블런더/실수 비교, 게임 복기·이름 변경
 */
export function LatestGameSpotlight({ game }: { game: GameResponse }) {
  const [renameOpen, setRenameOpen] = useState(false)
  const updateNote = useUpdateGameNote(game.id)
  const owner = getOwnerColor(game)
  const summary = game.analysisSummary

  return (
    <section aria-label="가장 최근 게임" className="grid grid-cols-[200px_minmax(0,1fr)] gap-7 border-b border-stone-200 p-6 dark:border-stone-800">
      <ResultBoard game={game} large />
      <div className="flex min-w-0 flex-col">
        <p className="flex items-center gap-3 text-[13px] text-stone-500 dark:text-stone-400">
          <span className="rounded bg-board-light/70 px-1.5 py-0.5 text-[11px] font-bold text-board-ink dark:bg-board-dark/25 dark:text-board-light">
            가장 최근
          </span>
          <span className="tabular-nums">{formatMonthDay(game.playedAt)}</span>
          <TimeControlChip timeControl={game.timeControl} />
          <GameMarks folders={game.folders} memo={game.memo} />
        </p>
        <h2 className="mt-2 text-[26px] font-extrabold leading-tight text-balance text-stone-900 dark:text-stone-50">
          {game.nickname ?? `${game.white.name} vs ${game.black.name}`}
        </h2>
        <p className="mt-1 truncate text-[13px] text-stone-500 dark:text-stone-400">{game.opening?.name ?? '오프닝 정보 없음'}</p>
        {game.nickname && (
          <p className="mt-2 text-[15px]">
            <PlayersLine game={game} />
          </p>
        )}
        {summary ? (
          <div className="mt-3 max-w-[490px] space-y-2.5">
            {(['white', 'black'] as const).map((color) => (
              <div key={color} className="grid grid-cols-[20px_124px_minmax(0,1fr)_auto] items-center gap-x-3">
                <KingIcon color={color} />
                <span className="flex min-w-0 items-center gap-1 text-[13px] font-medium text-stone-700 dark:text-stone-200">
                  <span className="truncate">{game[color].name}</span>
                  {owner === color && <MeChip />}
                </span>
                <CpMeter
                  cp={summary[color].acpl}
                  row
                  width="w-full"
                  fill={owner === color ? 'bg-stone-700 dark:bg-stone-200' : 'bg-stone-400 dark:bg-stone-500'}
                />
                <span className="w-[100px] pl-2">
                  <ErrorCounts side={summary[color]} />
                </span>
              </div>
            ))}
          </div>
        ) : (
          <p className="mt-3 text-[13px] text-stone-500 dark:text-stone-400">아직 분석하지 않은 게임입니다.</p>
        )}
        <div className="mt-auto flex items-center gap-1.5 pt-5">
          <Link to={`/games/${game.id}`} className={BTN_PRIMARY}>
            게임 복기
          </Link>
          <button type="button" aria-label="게임 이름 변경" title="게임 이름 변경" onClick={() => setRenameOpen(true)} className={ICON_BTN}>
            <Icon name="pencil" />
          </button>
        </div>
      </div>
      <GameRenameDialog
        game={game}
        open={renameOpen}
        onClose={() => setRenameOpen(false)}
        isPending={updateNote.isPending}
        onSubmit={(name) => updateNote.mutateAsync({ nickname: name, memo: game.memo ?? null })}
      />
    </section>
  )
}
