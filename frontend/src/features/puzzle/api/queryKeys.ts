import type { RandomPuzzleParams } from './puzzleApi'

/** random 키에 넣는 조건 — 직전 퍼즐(exclude)은 빼고 종류·필터·푼 퍼즐 포함 여부만 */
export type RandomPuzzleCondition = Omit<RandomPuzzleParams, 'exclude'>

export const puzzleKeys = {
  all: ['puzzles'] as const,
  /** seq: "다음 퍼즐"마다 1씩 올려 새 퍼즐을 받는다 (같은 조건이라도 새 키) */
  random: (condition: RandomPuzzleCondition, seq: number) => [...puzzleKeys.all, 'random', condition, seq] as const,
  themes: () => [...puzzleKeys.all, 'themes'] as const,
  mistakeCounts: () => [...puzzleKeys.all, 'mistake-counts'] as const,
}
