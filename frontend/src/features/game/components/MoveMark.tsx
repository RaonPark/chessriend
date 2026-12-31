import { MOVE_MARKS, type MoveMarkKind } from '../utils/moveSymbols'

interface MoveMarkProps {
  kind: MoveMarkKind
  title?: string
}

/** 줄 안에 놓는 작은 기호 딱지 — 기보, 대국자 바, 게임 목록, 퍼즐 메뉴, 분석 결과가 함께 쓴다 */
export function MoveMark({ kind, title }: MoveMarkProps) {
  const { symbol, className } = MOVE_MARKS[kind]
  return (
    <span
      title={title}
      className={`inline-flex h-4 min-w-4 shrink-0 items-center justify-center rounded-[4px] border border-current bg-mark-paper px-[3px] text-[10.5px] font-extrabold leading-none dark:bg-transparent ${className}`}
    >
      {symbol}
    </span>
  )
}
