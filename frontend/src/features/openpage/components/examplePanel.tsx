import type { ReactNode } from 'react'

/** 예시 화면 안의 판 */
export const EXAMPLE_PANEL =
  'rounded-lg bg-white ring-1 ring-stone-200 shadow-[0_6px_20px_-10px_rgba(91,53,23,.35)] dark:bg-surface-dark dark:shadow-none dark:ring-stone-800'

/** 왼쪽 보드, 오른쪽 설명 판 (좁으면 위아래) */
export function BoardSplit({ board, children }: { board: ReactNode; children: ReactNode }) {
  return (
    <div className="flex h-full flex-col items-center justify-center gap-3 @[560px]:flex-row @[560px]:gap-6">
      <div className="w-[60%] shrink-0 @[560px]:aspect-square @[560px]:h-full @[560px]:w-auto">{board}</div>
      <div className="w-full min-w-0 @[560px]:flex-1">{children}</div>
    </div>
  )
}
