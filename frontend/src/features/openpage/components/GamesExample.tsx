import { DateTile, PlayersLine, ResultBoard, TimeControlChip } from '@/features/game'
import type { GameResponse } from '@/features/game'
import { LISTED_GAMES } from '../utils/exampleGames'
import { at } from '../utils/timing'
import { EXAMPLE_PANEL } from './examplePanel'

/** 움직임이 시작하는 때(초). 1.5초에 끝난다 */
const T = { row: 0.12, rowGap: 0.14, meter: 0.65, counts: 1.0, columnGap: 0.1 }

const COLUMNS =
  'grid grid-cols-[44px_minmax(0,1fr)_auto] items-center gap-x-2.5 px-3 @[520px]:grid-cols-[34px_56px_minmax(0,1fr)_84px_84px] @[520px]:gap-x-5 @[520px]:px-5'

/** 내 게임: 실제 목록의 줄이 차례로 놓이고, cp loss 막대가 찬 뒤 블런더·실수 개수가 나타난다 */
export function GamesExample() {
  return (
    <div className="flex h-full items-center">
      <div className={`w-full overflow-hidden ${EXAMPLE_PANEL}`}>
        <div className={`${COLUMNS} h-9 text-[12px] font-semibold text-stone-500 dark:text-stone-400`}>
          <span className="hidden text-center @[520px]:block">날짜</span>
          <span className="col-span-2">게임</span>
          <span className="text-right">cp loss</span>
        </div>
        {LISTED_GAMES.map(({ game, cp, blunder, mistake }, i) => (
          <div
            key={game.id}
            style={at(T.row + i * T.rowGap)}
            className={`ex-rise ${COLUMNS} border-t border-stone-200 py-2.5 @[520px]:py-3 dark:border-stone-800`}
          >
            <span className="hidden @[520px]:block">
              {!sameDay(game, LISTED_GAMES[i - 1]?.game) && <DateTile iso={game.playedAt} compact />}
            </span>
            <ResultBoard game={game} />
            <ExampleGameInfo game={game} />
            <span className="flex flex-col items-end gap-1.5 @[520px]:contents">
              <span className="flex w-[58px] flex-col items-end gap-1 @[520px]:w-auto">
                <b className="text-[15px] leading-none tabular-nums">{cp}</b>
                <span className="block h-1 w-full overflow-hidden rounded-full bg-stone-200 dark:bg-stone-700">
                  <span
                    className="ex-grow block h-full rounded-full bg-stone-600 dark:bg-stone-300"
                    style={at(T.meter + i * T.columnGap, { width: `${cp}%` })}
                  />
                </span>
              </span>
              <span className="ex-fade flex gap-2.5 @[520px]:flex-col @[520px]:gap-0.5" style={at(T.counts + i * T.columnGap)}>
                <Count mark="??" label="블런더" count={blunder} tone="text-blunder dark:text-blunder-dark" />
                <Count mark="?" label="실수" count={mistake} tone="text-mistake dark:text-mistake-dark" />
              </span>
            </span>
          </div>
        ))}
      </div>
    </div>
  )
}

/** 이름(있으면) · 대국자 · 시간 · 오프닝 — 목록과 가져오기 예시가 함께 쓴다 */
export function ExampleGameInfo({ game }: { game: GameResponse }) {
  return (
    <span className="min-w-0">
      {game.nickname && <span className="mb-0.5 block truncate text-[14px] font-bold text-stone-900 dark:text-stone-50">{game.nickname}</span>}
      <span className="flex min-w-0 text-[14px]">
        <PlayersLine game={game} />
      </span>
      <span className="mt-1 flex min-w-0 items-center gap-2.5 text-[12px]">
        <TimeControlChip timeControl={game.timeControl} />
        <span className="truncate text-stone-500 dark:text-stone-400">{game.opening?.name}</span>
      </span>
    </span>
  )
}

function Count({ mark, label, count, tone }: { mark: string; label: string; count: number; tone: string }) {
  return (
    <span className="flex items-baseline gap-1.5">
      <i className={`text-[13px] font-[850] leading-none tracking-[-0.04em] ${tone}`}>{mark}</i>
      <span className="hidden text-[12px] text-stone-700 @[520px]:inline dark:text-stone-300">{label}</span>
      <b className="text-[13px] tabular-nums @[520px]:ml-auto">{count}</b>
    </span>
  )
}

function sameDay(a: GameResponse, b: GameResponse | undefined): boolean {
  return a.playedAt.slice(0, 10) === b?.playedAt.slice(0, 10)
}
