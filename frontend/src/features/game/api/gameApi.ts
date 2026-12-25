import { apiFetch, ApiError } from '@/shared/api/apiClient'
import { getVisitorId, visitorHeaders } from '@/shared/api/visitorId'
import type { PagedResponse } from '@/shared/types/api'
import type { AnalysisRunStatus, AnnotationRequest, CreateGameFromPgnRequest, GameDetailResponse, GameFilter, GameNote, GameResponse, GameSource, ImportParams, ImportStatus, OpeningFamily, OpeningQuery, OpeningSummary } from '../types/game'

export async function fetchGames(filters: GameFilter = {}): Promise<PagedResponse<GameResponse>> {
  const params = new URLSearchParams()
  if (filters.page != null) params.set('page', String(filters.page))
  if (filters.size != null) params.set('size', String(filters.size))
  if (filters.source) params.set('source', filters.source)
  // 여러 개는 같은 이름으로 반복한다: ?timeCategory=BULLET&timeCategory=ULTRABULLET
  filters.timeCategories?.forEach((category) => params.append('timeCategory', category))
  if (filters.outcome) params.set('outcome', filters.outcome)
  if (filters.ratingBand) params.set('ratingBand', filters.ratingBand)
  if (filters.openingFamily) params.set('openingFamily', filters.openingFamily)
  if (filters.openingVariation) params.set('openingVariation', filters.openingVariation)
  if (filters.openingBase) params.set('openingBase', 'true')
  if (filters.folderId) params.set('folderId', filters.folderId)
  if (filters.analyzed) params.set('analyzed', 'true')

  const query = params.toString()
  return apiFetch(`/api/games${query ? `?${query}` : ''}`)
}

export async function fetchGame(id: string): Promise<GameDetailResponse> {
  return apiFetch(`/api/games/${id}`)
}

export async function createGameFromPgn(req: CreateGameFromPgnRequest): Promise<GameResponse> {
  return apiFetch('/api/games/from-pgn', {
    method: 'POST',
    body: JSON.stringify(req),
  })
}

export async function deleteGame(id: string): Promise<void> {
  const res = await fetch(`/api/games/${id}`, { method: 'DELETE' })
  if (!res.ok) {
    const body = await res.json().catch(() => null)
    throw new ApiError(res.status, body?.message ?? res.statusText)
  }
}

export async function deleteGames(ids: string[]): Promise<void> {
  const res = await fetch('/api/games/batch', {
    method: 'DELETE',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(ids),
  })
  if (!res.ok) {
    const body = await res.json().catch(() => null)
    throw new ApiError(res.status, body?.message ?? res.statusText)
  }
}

export async function deleteAllGames(): Promise<void> {
  const res = await fetch('/api/games/all', { method: 'DELETE' })
  if (!res.ok) {
    const body = await res.json().catch(() => null)
    throw new ApiError(res.status, body?.message ?? res.statusText)
  }
}

export async function updateAnnotations(id: string, annotations: AnnotationRequest): Promise<void> {
  await apiFetch(`/api/games/${id}/annotations`, {
    method: 'PUT',
    body: JSON.stringify(annotations),
  })
}

/**
 * 백엔드 Stockfish 초기 분석 SSE.
 * - event: progress  data: { current, total }
 * - event: complete  data: GameAnalysisResponse
 *
 * EventSource 는 헤더를 붙일 수 없어 방문자 ID 를 쿼리로 보낸다.
 */
export function createAnalysisRunEventSource(gameId: string): EventSource {
  const query = new URLSearchParams({ visitorId: getVisitorId() })
  return new EventSource(`/api/games/${gameId}/analysis/run?${query}`)
}

/**
 * 게임 분석을 시작할 수 있는지.
 * 분석은 EventSource라 429(한도 초과)를 읽지 못하므로, 누르기 전에 이걸로 확인한다.
 */
export async function fetchAnalysisRunStatus(gameId: string): Promise<AnalysisRunStatus> {
  return apiFetch(`/api/games/${gameId}/analysis/run/status`, { headers: visitorHeaders() })
}

export function createImportEventSource(params: ImportParams): EventSource {
  const query = new URLSearchParams()
  query.set('source', params.source)
  query.set('username', params.username)
  if (params.max != null) query.set('max', String(params.max))
  if (params.since) query.set('since', params.since)
  if (params.until) query.set('until', params.until)
  if (params.timeCategory) query.set('timeCategory', params.timeCategory)
  if (params.rated != null) query.set('rated', String(params.rated))

  return new EventSource(`/api/games/import?${query}`)
}

/**
 * 가져오기 상태 — 마지막으로 가져온 게임 시각과 남은 쿨다운.
 * 가져오기는 EventSource라 429(쿨다운)를 읽지 못하므로, 누르기 전에 이걸로 확인한다.
 */
export async function fetchImportStatus(source: GameSource, username: string): Promise<ImportStatus> {
  const query = new URLSearchParams({ source, username })
  return apiFetch(`/api/games/import/status?${query}`)
}

/** LNB "오프닝별": 패밀리 → 바리에이션 2단계 게임 수 (많은 순) */
export async function fetchOpeningGroups(): Promise<OpeningFamily[]> {
  return apiFetch('/api/games/openings')
}

/** 오프닝 머리판: 대표 장면·수순, 전적, 내 쪽 cp loss 평균 (목록 필터와 상관없이 그 오프닝 전체) */
export async function fetchOpeningSummary(opening: OpeningQuery): Promise<OpeningSummary> {
  const params = new URLSearchParams()
  if (opening.openingFamily) params.set('openingFamily', opening.openingFamily)
  if (opening.openingVariation) params.set('openingVariation', opening.openingVariation)
  if (opening.openingBase) params.set('openingBase', 'true')
  return apiFetch(`/api/games/openings/summary?${params}`)
}

/** 게임 애칭·메모 저장 (둘 다 보냄 — 빈 값은 지움). 정리된 값을 돌려줌 */
export async function updateGameNote(id: string, note: GameNote): Promise<GameNote> {
  return apiFetch(`/api/games/${id}/note`, { method: 'PUT', body: JSON.stringify(note) })
}
