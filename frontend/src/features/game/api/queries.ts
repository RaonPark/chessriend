import { keepPreviousData, queryOptions, useQuery } from '@tanstack/react-query'
import { fetchAnalysisRunStatus, fetchGame, fetchGames, fetchOpeningGroups, fetchOpeningSummary } from './gameApi'
import { folderKeys, gameKeys } from './queryKeys'
import { fetchFolders } from './folderApi'
import type { GameFilter, OpeningQuery } from '../types/game'

/** 필터·쪽을 바꾸는 동안에는 앞 목록을 그대로 두고 새 목록이 오면 바꾼다 (판이 깜빡이거나 필터 줄이 닫히지 않게) */
export function useGames(filters: GameFilter = {}) {
  return useQuery({
    queryKey: gameKeys.list(filters),
    queryFn: () => fetchGames(filters),
    placeholderData: keepPreviousData,
  })
}

export function useGame(id: string) {
  return useQuery({
    queryKey: gameKeys.detail(id),
    queryFn: () => fetchGame(id),
  })
}

/** 다른 게임 분석이 끝났는지 다시 확인하는 간격 */
export const ANALYSIS_STATUS_POLL_MS = 5000

export function analysisRunStatusOptions(gameId: string) {
  return queryOptions({
    queryKey: gameKeys.analysisRunStatus(gameId),
    queryFn: () => fetchAnalysisRunStatus(gameId),
    // 다른 탭에서 분석을 시작했거나 끝났을 수 있으니 볼 때마다 새로 받는다
    staleTime: 0,
  })
}

/** 게임 분석을 시작할 수 있는지. 다른 게임을 분석하는 동안에는 끝날 때까지 주기적으로 다시 확인한다 */
export function useAnalysisRunStatus(gameId: string, { enabled }: { enabled: boolean }) {
  return useQuery({
    ...analysisRunStatusOptions(gameId),
    enabled,
    refetchInterval: (query) =>
      query.state.data?.blockedBy === 'CONCURRENT_LIMIT' ? ANALYSIS_STATUS_POLL_MS : false,
  })
}

/** enabled=false면 조회를 미룸 (예: 우클릭 메뉴를 열 때만 조회) */
export function useFolders({ enabled = true }: { enabled?: boolean } = {}) {
  return useQuery({
    queryKey: folderKeys.all,
    queryFn: fetchFolders,
    enabled,
  })
}

export function useOpeningGroups() {
  return useQuery({
    queryKey: gameKeys.openings(),
    queryFn: fetchOpeningGroups,
  })
}

/** 오프닝 머리판. 오프닝을 고르지 않았으면(openingFamily 없음) 조회하지 않는다 */
export function useOpeningSummary(opening: OpeningQuery) {
  return useQuery({
    queryKey: gameKeys.openingSummary(opening),
    queryFn: () => fetchOpeningSummary(opening),
    enabled: Boolean(opening.openingFamily),
  })
}
