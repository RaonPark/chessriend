import { useQuery } from '@tanstack/react-query'
import { fetchMistakeCounts, fetchPuzzleThemes, fetchRandomPuzzle } from './puzzleApi'
import { puzzleKeys, type RandomPuzzleCondition } from './queryKeys'

interface UseRandomPuzzleArgs {
  /** 종류·필터·푼 퍼즐 포함 여부 */
  condition: RandomPuzzleCondition
  seq: number
  /** 직전 퍼즐 ID. 키에 넣지 않는다 — 새 퍼즐은 seq 로만 요청 */
  exclude: string | null
}

/**
 * 무작위 퍼즐. 푸는 도중 창 포커스 등으로 다시 받아 퍼즐이 바뀌면 안 되므로
 * 자동 재조회를 끄고(staleTime: Infinity), "다음 퍼즐"은 seq 를 올려 새 키로 받는다.
 */
export function useRandomPuzzle({ condition, seq, exclude }: UseRandomPuzzleArgs) {
  return useQuery({
    queryKey: puzzleKeys.random(condition, seq),
    queryFn: () => fetchRandomPuzzle({ ...condition, exclude }),
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  })
}

/** 전술 퍼즐의 전체·테마별 수와 남은 수 (왼쪽 테마 메뉴) */
export function usePuzzleThemes() {
  return useQuery({
    queryKey: puzzleKeys.themes(),
    queryFn: fetchPuzzleThemes,
  })
}

/** 내 실수 퍼즐의 전체·종류별·장면별 수와 남은 수 (왼쪽 내 실수 메뉴) — 그 탭을 볼 때만 받는다 */
export function useMistakeCounts(enabled: boolean) {
  return useQuery({
    queryKey: puzzleKeys.mistakeCounts(),
    queryFn: fetchMistakeCounts,
    enabled,
  })
}
