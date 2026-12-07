import type { PuzzleTheme } from '../types/puzzle'

export const puzzleKeys = {
  all: ['puzzles'] as const,
  /** seq: "다음 퍼즐"마다 1씩 올려 새 퍼즐을 받는다 (같은 조건이라도 새 키) */
  random: (theme: PuzzleTheme | null, includeSolved: boolean, seq: number) =>
    [...puzzleKeys.all, 'random', theme, includeSolved, seq] as const,
  themes: () => [...puzzleKeys.all, 'themes'] as const,
}
