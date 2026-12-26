import { at } from '../utils/timing'
import { ExampleBoard } from './ExampleBoard'
import { BoardSplit, EXAMPLE_PANEL } from './examplePanel'

/** 움직임이 시작하는 때(초). 1.6초에 끝난다 */
const T = { move: 0.25, land: 0.65, mark: 0.7, head: 0.9, played: 1.1, found: 1.25 }

/** 퍼즐: 정답 수를 두면 ✓ 가 뜨고, 실전에서 둔 수와 나란히 놓인다 */
export function PuzzleExample() {
  return (
    <BoardSplit
      board={
        <ExampleBoard
          placement="6k1/p2qb2p/4b1p1/2N1n3/P2p1r2/5P1P/2PNQP2/B3R1K1"
          move={{ from: 'e4', to: 'c5', startAt: T.move, landAt: T.land }}
          mark={
            <span style={at(T.mark)} className="ex-pop absolute -right-[6%] -top-[6%] h-[36%] w-[36%] drop-shadow-sm">
              <CorrectMark />
            </span>
          }
        />
      }
    >
      <div className={`overflow-hidden ${EXAMPLE_PANEL}`}>
        <div
          style={at(T.head)}
          className="ex-rise flex items-center gap-2 border-b border-win/20 bg-win/[0.07] px-3 py-2.5 @[560px]:px-4 @[560px]:py-4 dark:border-win-dark/20 dark:bg-win-dark/[0.07]"
        >
          <span className="h-6 w-6 shrink-0">
            <CorrectMark />
          </span>
          <b className="text-[16px] font-extrabold text-win @[560px]:text-[18px] dark:text-win-dark">정답</b>
          <span className="ml-auto rounded-full bg-board-light/70 px-2 py-0.5 text-[12px] font-semibold text-board-ink dark:bg-board-dark/25 dark:text-board-light">
            포크
          </span>
        </div>
        <div className="px-3 py-1 @[560px]:px-4 @[560px]:py-2">
          <Line label="실전에서 둔 수" san="34.Bxd4" startAt={T.played} />
          <Line label="이번에 찾은 수" san="34.Nc5" startAt={T.found} />
        </div>
      </div>
    </BoardSplit>
  )
}

function Line({ label, san, startAt }: { label: string; san: string; startAt: number }) {
  return (
    <p style={at(startAt)} className="ex-rise flex h-9 items-center text-[13px] text-stone-700 @[560px]:h-11 @[560px]:text-[15px] dark:text-stone-300">
      {label}
      <b className="ml-auto text-[14px] tabular-nums text-stone-900 @[560px]:text-[17px] dark:text-stone-50">{san}</b>
    </p>
  )
}

function CorrectMark() {
  return (
    <svg viewBox="0 0 24 24" className="block h-full w-full">
      <circle cx="12" cy="12" r="11" className="fill-win stroke-white" strokeWidth="1.5" />
      <path d="m7 12.5 3.2 3.2L17 9" fill="none" className="stroke-white" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}
