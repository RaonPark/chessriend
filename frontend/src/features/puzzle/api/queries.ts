import { useQuery } from '@tanstack/react-query'
import { fetchPuzzleThemes, fetchRandomPuzzle } from './puzzleApi'
import { puzzleKeys } from './queryKeys'
import type { PuzzleTheme } from '../types/puzzle'

interface UseRandomPuzzleArgs {
  theme: PuzzleTheme | null
  /** 푼 퍼즐도 낸다 ("푼 퍼즐 다시 풀기") */
  includeSolved: boolean
  seq: number
  /** 직전 퍼즐 ID. 키에 넣지 않는다 — 새 퍼즐은 seq 로만 요청 */
  exclude: string | null
}

/**
 * 무작위 퍼즐. 푸는 도중 창 포커스 등으로 다시 받아 퍼즐이 바뀌면 안 되므로
 * 자동 재조회를 끄고(staleTime: Infinity), "다음 퍼즐"은 seq 를 올려 새 키로 받는다.
 */
export function useRandomPuzzle({ theme, includeSolved, seq, exclude }: UseRandomPuzzleArgs) {
  return useQuery({
    queryKey: puzzleKeys.random(theme, includeSolved, seq),
    queryFn: () => fetchRandomPuzzle({ exclude, theme, includeSolved }),
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  })
}

/** 전체·테마별 퍼즐 수와 남은 수 ("테마 골라 풀기" 칩) */
export function usePuzzleThemes() {
  return useQuery({
    queryKey: puzzleKeys.themes(),
    queryFn: fetchPuzzleThemes,
  })
}
