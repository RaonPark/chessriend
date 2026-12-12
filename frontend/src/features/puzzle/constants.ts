/**
 * 퍼즐 카드 아래 버튼 — 한 줄의 버튼은 같은 크기(칸 폭 grid)로 둔다.
 * 퍼즐 풀기(PuzzleSolver)와 분석 보드(PuzzleAnalysis)가 함께 쓴다.
 */
export const PUZZLE_PRIMARY_BUTTON =
  'inline-flex h-10 w-full items-center justify-center gap-1.5 whitespace-nowrap rounded-lg bg-amber-800 px-2 text-sm font-semibold text-amber-50 transition hover:bg-amber-900 dark:bg-amber-700 dark:hover:bg-amber-600'
export const PUZZLE_SECONDARY_BUTTON =
  'inline-flex h-10 w-full items-center justify-center gap-1.5 whitespace-nowrap rounded-lg border border-amber-300 bg-white px-2 text-sm font-medium text-amber-800 transition hover:bg-amber-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-gray-600 dark:bg-gray-800 dark:text-amber-300 dark:hover:bg-gray-700'
