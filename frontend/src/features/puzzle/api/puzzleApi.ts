import { apiFetch } from '@/shared/api/apiClient'
import { visitorHeaders } from '@/shared/api/visitorId'
import type {
  GamePhase,
  MistakeClassification,
  MistakeCountsResponse,
  PuzzleMode,
  PuzzleOutcome,
  PuzzleTheme,
  PuzzleThemeCountsResponse,
  RandomPuzzleResponse,
} from '../types/puzzle'

export interface RandomPuzzleParams {
  /** 직전 퍼즐 ID — 가능하면 같은 퍼즐을 연달아 내지 않음 */
  exclude?: string | null
  /** 퍼즐 종류 — 전술이면 보내지 않는다(백엔드 기본 TACTIC) */
  mode?: PuzzleMode
  /** 전술만 */
  theme?: PuzzleTheme | null
  /** 내 실수만 — 실전에서 둔 내 수의 분류 */
  classification?: MistakeClassification | null
  /** 내 실수만 — 장면 단계 */
  phase?: GamePhase | null
  /** 푼 퍼즐도 낸다 ("푼 퍼즐 다시 풀기") */
  includeSolved?: boolean
}

/** 무작위 퍼즐 — 이 브라우저가 이미 푼 퍼즐은 빼고 (방문자 ID 헤더) */
export async function fetchRandomPuzzle({
  exclude,
  mode,
  theme,
  classification,
  phase,
  includeSolved,
}: RandomPuzzleParams = {}): Promise<RandomPuzzleResponse> {
  const params = new URLSearchParams()
  if (exclude) params.set('exclude', exclude)
  if (mode && mode !== 'TACTIC') params.set('mode', mode)
  if (theme) params.set('theme', theme)
  if (classification) params.set('classification', classification)
  if (phase) params.set('phase', phase)
  if (includeSolved) params.set('includeSolved', 'true')
  const query = params.toString()
  return apiFetch(`/api/puzzles/random${query ? `?${query}` : ''}`, { headers: visitorHeaders() })
}

/** 전술 퍼즐 수 — 전체·테마별 */
export async function fetchPuzzleThemes(): Promise<PuzzleThemeCountsResponse> {
  return apiFetch('/api/puzzles/themes', { headers: visitorHeaders() })
}

/** 내 실수 퍼즐 수 — 전체·종류별·장면별 */
export async function fetchMistakeCounts(): Promise<MistakeCountsResponse> {
  return apiFetch('/api/puzzles/mistake-counts', { headers: visitorHeaders() })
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
