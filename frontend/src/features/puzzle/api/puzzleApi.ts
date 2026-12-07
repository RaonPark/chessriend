import { apiFetch } from '@/shared/api/apiClient'
import { visitorHeaders } from '@/shared/api/visitorId'
import type { PuzzleOutcome, PuzzleTheme, PuzzleThemeCountsResponse, RandomPuzzleResponse } from '../types/puzzle'

export interface RandomPuzzleParams {
  /** 직전 퍼즐 ID — 가능하면 같은 퍼즐을 연달아 내지 않음 */
  exclude?: string | null
  theme?: PuzzleTheme | null
  /** 푼 퍼즐도 낸다 ("푼 퍼즐 다시 풀기") */
  includeSolved?: boolean
}

/** 무작위 퍼즐 — 이 브라우저가 이미 푼 퍼즐은 빼고 (방문자 ID 헤더) */
export async function fetchRandomPuzzle({ exclude, theme, includeSolved }: RandomPuzzleParams = {}): Promise<RandomPuzzleResponse> {
  const params = new URLSearchParams()
  if (exclude) params.set('exclude', exclude)
  if (theme) params.set('theme', theme)
  if (includeSolved) params.set('includeSolved', 'true')
  const query = params.toString()
  return apiFetch(`/api/puzzles/random${query ? `?${query}` : ''}`, { headers: visitorHeaders() })
}

export async function fetchPuzzleThemes(): Promise<PuzzleThemeCountsResponse> {
  return apiFetch('/api/puzzles/themes', { headers: visitorHeaders() })
}

/** 퍼즐 결과 기록 — 이후 이 브라우저에는 그 퍼즐을 다시 내지 않는다 (첫 기록만 남음) */
export async function recordPuzzleAttempt(
  puzzleId: string,
  attempt: { outcome: PuzzleOutcome; hintUsed: boolean },
): Promise<void> {
  return apiFetch(`/api/puzzles/${puzzleId}/attempts`, {
    method: 'POST',
    headers: visitorHeaders(),
    body: JSON.stringify(attempt),
  })
}
