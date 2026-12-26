import { MOVE_SYMBOLS } from '@/features/game'
import { at } from '../utils/timing'
import { ExampleBoard } from './ExampleBoard'
import { BoardSplit, EXAMPLE_PANEL } from './examplePanel'

/** 움직임이 시작하는 때(초). 1.75초에 끝난다 */
const T = { move: 0.25, land: 0.7, badge: 0.75, redArrow: 0.95, orangeArrow: 1.15, memo: 1.4 }

/** Evergreen Game (Anderssen–Dufresne, 1852) 19~21수. 분류는 이 앱이 분석한 결과다 */
const MOVES = [
  { number: 19, white: { san: 'Rad1' }, black: { san: 'Qxf3', kind: 'mistake' } },
  { number: 20, white: { san: 'Rxe7+' }, black: { san: 'Nxe7', kind: 'inaccuracy' } },
  { number: 21, white: { san: 'Qxd7+', kind: 'brilliant' }, black: null },
] as const

const KIND_BG = {
  mistake: 'bg-orange-50 dark:bg-orange-900/25',
  inaccuracy: 'bg-yellow-50 dark:bg-yellow-900/25',
  brilliant: '',
}

type Kind = keyof typeof KIND_BG

/** 복기: 퀸이 움직이고 !! 가 붙은 뒤, 화살표와 메모가 남는다 */
export function ReviewExample() {
  const brilliant = MOVE_SYMBOLS.brilliant
  return (
    <BoardSplit
      board={
        <ExampleBoard
          placement="1r2k1r1/pbpQnp1p/1b3P2/8/8/B1PB1q2/P4PPP/3R2K1"
          move={{ from: 'a4', to: 'd7', startAt: T.move, landAt: T.land, captured: 'bP' }}
          mark={
            <span
              style={at(T.badge)}
              className={`ex-pop absolute -right-[9%] -top-[9%] flex h-[42%] w-[42%] items-center justify-center rounded-full text-[clamp(9px,2.6cqw,19px)] font-[850] italic leading-none tracking-[-0.04em] text-white shadow ${brilliant.badgeClassName}`}
            >
              {brilliant.symbol}
            </span>
          }
          arrows={[
            { from: 'a3', to: 'e7', color: '#dc2626', startAt: T.redArrow },
            { from: 'd3', to: 'f5', color: '#f59e0b', startAt: T.orangeArrow },
          ]}
        />
      }
    >
      <div className={`hidden p-2 text-[15px] @[560px]:block ${EXAMPLE_PANEL}`}>
        {MOVES.map(({ number, white, black }) => (
          <div key={number} className="grid grid-cols-[24px_1fr_1fr] items-center gap-x-1">
            <span className="text-right text-[12px] tabular-nums text-stone-500 dark:text-stone-400">{number}</span>
            <MoveCell san={white.san} kind={'kind' in white ? white.kind : undefined} current={black === null} />
            {black ? <MoveCell san={black.san} kind={black.kind} /> : <span />}
          </div>
        ))}
      </div>
      <div style={at(T.memo)} className={`ex-rise p-3 @[560px]:mt-3 @[560px]:p-4 ${EXAMPLE_PANEL}`}>
        <p className="flex items-center gap-2">
          <b className="text-[14px] tabular-nums @[560px]:text-[15px]">21. Qxd7+</b>
          <span className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[12px] font-bold text-white ${brilliant.badgeClassName}`}>
            <i className="font-[850] leading-none tracking-[-0.04em]">{brilliant.symbol}</i>
            {brilliant.koLabel}
          </span>
        </p>
        <p className="mt-2 break-keep text-[13px] leading-[1.5] @[560px]:text-[15px] @[560px]:leading-[1.55]">
          퀸 희생! 킹이 받으면 22.Bf5+ Ke8 23.Bd7+ Kf8 24.Bxe7# 로 메이트.
        </p>
      </div>
    </BoardSplit>
  )
}

function MoveCell({ san, kind, current = false }: { san: string; kind?: Kind; current?: boolean }) {
  return (
    <span
      style={current ? at(T.land) : undefined}
      className={`flex h-9 items-center gap-1.5 rounded-md px-2.5 ${
        current
          ? 'ex-fade bg-board-light/60 font-bold text-board-ink dark:bg-board-dark/25 dark:text-board-light'
          : kind ? KIND_BG[kind] : ''
      }`}
    >
      {san}
      {kind && <i className={`text-[13px] font-[850] leading-none tracking-[-0.04em] ${MOVE_SYMBOLS[kind].className}`}>{MOVE_SYMBOLS[kind].symbol}</i>}
    </span>
  )
}
