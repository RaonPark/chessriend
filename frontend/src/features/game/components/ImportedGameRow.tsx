import { Link } from 'react-router-dom'
import { DateTile, PlayersLine, ResultBoard } from './GameBadges'
import { TimeControlChip } from './TimeCategoryIcon'
import { openingFamilyOf } from '../utils/gameDisplay'
import type { GameResponse } from '../types/game'

/**
 * 가져오기 결과 한 줄 — 홈 목록 행을 줄인 모양 (날짜·보드·대국자·시간·오프닝).
 * 막 가져온 게임은 분석 전이라 cp loss 칸이 없다. 누르면 복기 화면으로 간다
 */
export function ImportedGameRow({ game }: { game: GameResponse }) {
  return (
    <Link
      to={`/games/${game.id}`}
      className="grid grid-cols-[34px_44px_minmax(0,1fr)] items-center gap-x-4 border-b border-stone-100 px-5 py-2.5 last:border-b-0 hover:bg-stone-50 dark:border-stone-800 dark:hover:bg-white/[0.03]"
    >
      <DateTile iso={game.playedAt} compact />
      <ResultBoard game={game} />
      <span className="min-w-0">
        <span className="flex min-w-0 text-[14px]">
          <PlayersLine game={game} />
        </span>
        <span className="mt-1 flex min-w-0 items-center gap-2.5 text-[12px]">
          <TimeControlChip timeControl={game.timeControl} />
          <span title={game.opening?.name} className="truncate text-stone-500 dark:text-stone-400">
            {game.opening ? openingFamilyOf(game.opening.name) : '오프닝 정보 없음'}
          </span>
        </span>
      </span>
    </Link>
  )
}
