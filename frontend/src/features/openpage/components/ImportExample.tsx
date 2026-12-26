import type { ReactNode } from 'react'
import { DateTile, ResultBoard } from '@/features/game'
import { Icon } from '@/shared/components/Icon'
import { BTN_PRIMARY, BTN_SECONDARY } from '@/shared/styles/buttonStyles'
import { IMPORTED_GAMES } from '../utils/exampleGames'
import { at } from '../utils/timing'
import { EXAMPLE_PANEL } from './examplePanel'
import { ExampleGameInfo } from './GamesExample'

/** 움직임이 시작하는 때(초). 2.4초에 끝난다 */
const T = { type: 0.2, press: 0.75, busy: 0.95, row: 1.1, rowGap: 0.28, done: 2.2 }

/** 가져오기: 닉네임이 적히고, 「가져오기 시작」이 눌리고, 게임이 하나씩 들어온다 */
export function ImportExample() {
  return (
    <div className="flex flex-col gap-3 @[560px]:grid @[560px]:h-full @[560px]:grid-cols-[minmax(0,11fr)_minmax(0,13fr)] @[560px]:items-center @[560px]:gap-4">
      <div className={EXAMPLE_PANEL}>
        <div className="hidden gap-5 border-b border-stone-200 px-4 text-[13px] @[560px]:flex dark:border-stone-800">
          <span className="-mb-px border-b-2 border-brand py-2.5 font-bold text-stone-900 dark:border-brand-dark dark:text-stone-50">온라인에서 가져오기</span>
          <span className="py-2.5 text-stone-700 dark:text-stone-300">PGN으로 가져오기</span>
        </div>
        <div className="space-y-3.5 p-4">
          <Field label="플랫폼 선택">
            <div className="grid grid-cols-2 gap-2.5">
              <Platform name="Lichess" selected />
              <Platform name="Chess.com" />
            </div>
          </Field>
          <Field label="Lichess 닉네임">
            <div className="flex h-10 items-center rounded-md border border-stone-300 bg-white px-3 text-[14px] dark:border-stone-700 dark:bg-page-dark">
              <span className="ex-type" style={at(T.type)}>alice</span>
            </div>
          </Field>
          <div className="hidden @[560px]:block">
            <Field label="가져올 경기 수">
              <div className="flex gap-1 rounded-md bg-stone-100 p-0.5 dark:bg-white/[0.06]">
                {[10, 50, 100, 200].map((count, i) => (
                  <span
                    key={count}
                    className={`flex h-8 flex-1 items-center justify-center whitespace-nowrap rounded-[5px] text-[12px] ${
                      i === 0
                        ? 'bg-white font-bold text-stone-900 shadow-sm dark:bg-stone-700 dark:text-white'
                        : 'text-stone-600 dark:text-stone-300'
                    }`}
                  >
                    최근 {count}경기
                  </span>
                ))}
              </div>
            </Field>
          </div>
          <span className={`ex-press ${BTN_PRIMARY}`} style={at(T.press)}>
            <Icon name="download" />
            가져오기 시작
          </span>
        </div>
      </div>
      <div className={`ex-fade min-w-0 overflow-hidden ${EXAMPLE_PANEL}`} style={at(T.busy)}>
        {/* 「가져오는 중」과 「가져왔습니다」를 같은 자리에 겹쳐 둔다 */}
        <div className="grid h-[52px] items-center px-4 text-[14px] font-semibold">
          <span className="ex-busy col-start-1 row-start-1 flex items-center gap-2.5" style={at(T.busy, { '--dur': `${T.done - T.busy}s` })}>
            <span className="ex-spin h-4 w-4 rounded-full border-2 border-board-light border-t-brand dark:border-stone-700 dark:border-t-brand-dark" style={at(T.busy)} />
            가져오는 중...
          </span>
          <span className="ex-fade col-start-1 row-start-1 flex items-center gap-2.5" style={at(T.done)}>
            <span className="text-win dark:text-win-dark">
              <Icon name="check" className="h-5 w-5" />
            </span>
            총 {IMPORTED_GAMES.length}개 게임을 가져왔습니다.
            <span className="ml-auto hidden @[720px]:block">
              <span className={`${BTN_SECONDARY} h-8 whitespace-nowrap px-3`}>
                내 게임에서 보기
                <Icon name="arrowRight" />
              </span>
            </span>
          </span>
        </div>
        {IMPORTED_GAMES.map((game, i) => (
          <div
            key={game.id}
            style={at(T.row + i * T.rowGap)}
            className="ex-in grid grid-cols-[44px_minmax(0,1fr)] items-center gap-x-3 border-t border-stone-200 px-4 py-2.5 @[520px]:grid-cols-[34px_44px_minmax(0,1fr)] @[520px]:gap-x-4 dark:border-stone-800"
          >
            <span className="hidden @[520px]:block">
              <DateTile iso={game.playedAt} compact />
            </span>
            <ResultBoard game={game} />
            <ExampleGameInfo game={game} />
          </div>
        ))}
      </div>
    </div>
  )
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <p className="mb-1.5 text-[13px] font-bold text-stone-800 dark:text-stone-100">{label}</p>
      {children}
    </div>
  )
}

function Platform({ name, selected = false }: { name: string; selected?: boolean }) {
  return (
    <div
      className={`relative rounded-lg border px-3 py-2.5 ${
        selected
          ? 'border-brand bg-board-light/25 ring-1 ring-brand dark:border-brand-dark dark:bg-board-dark/10 dark:ring-brand-dark'
          : 'border-stone-200 dark:border-stone-700'
      }`}
    >
      <span className="block text-[14px] font-bold text-stone-900 dark:text-stone-50">{name}</span>
      {selected && (
        <span className="absolute right-2.5 top-1/2 flex h-5 w-5 -translate-y-1/2 items-center justify-center rounded-full bg-brand text-white dark:bg-brand-dark dark:text-page-dark">
          <Icon name="check" className="h-3 w-3" />
        </span>
      )}
    </div>
  )
}
