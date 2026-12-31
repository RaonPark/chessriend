import { MOVE_MARKS, type MoveMarkKind } from '../utils/moveSymbols'

/** 지금 보는 수 옆의 분류 칩 — 기호 + 한국어 이름 */
export function MoveChip({ kind }: { kind: MoveMarkKind }) {
  const { symbol, koLabel, className } = MOVE_MARKS[kind]
  return (
    <span
      data-testid="move-feedback-label"
      className={`inline-flex items-center gap-1 rounded-full border border-current/40 bg-current/10 px-2 py-0.5 text-[12px] font-bold dark:bg-current/15 ${className}`}
    >
      <b className="font-extrabold">{symbol}</b>
      {koLabel}
    </span>
  )
}
