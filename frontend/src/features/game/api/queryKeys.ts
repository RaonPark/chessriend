import type { GameFilter, GameSource, OpeningQuery } from '../types/game'

export const gameKeys = {
  all: ['games'] as const,
  lists: () => [...gameKeys.all, 'list'] as const,
  list: (filters: GameFilter) => [...gameKeys.lists(), filters] as const,
  details: () => [...gameKeys.all, 'detail'] as const,
  detail: (id: string) => [...gameKeys.details(), id] as const,
  openings: () => [...gameKeys.all, 'openings'] as const,
  openingSummary: (opening: OpeningQuery) => [...gameKeys.openings(), 'summary', opening] as const,
  analysisRunStatus: (id: string) => [...gameKeys.all, 'analysisRunStatus', id] as const,
  importStatuses: () => [...gameKeys.all, 'importStatus'] as const,
  // 닉네임은 대소문자를 구분하지 않는다 (서버의 쿨다운·마지막 게임 조회와 같은 기준)
  importStatus: (source: GameSource, username: string) =>
    [...gameKeys.importStatuses(), source, username.toLowerCase()] as const,
}

export const folderKeys = {
  all: ['folders'] as const,
}
