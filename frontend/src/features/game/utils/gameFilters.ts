import type { GameFilter, GameOutcomeFilter, GameSource, RatingBand, TimeCategory } from '../types/game'

/** 목록 필터 값 (페이지 정보 제외) */
export interface GameFilterValue {
  source?: GameSource
  timeCategory?: TimeCategory
  outcome?: GameOutcomeFilter
  /** 상대 레이팅 구간 */
  ratingBand?: RatingBand
}

/** LNB에서 고른 범위 */
export type LnbSelection =
  | { type: 'all' }
  | { type: 'folder'; id: string; name: string }
  /**
   * 오프닝. variation 없음(undefined) = 패밀리 전체, 문자열 = 그 바리에이션(하위 바리에이션 포함),
   * null = 바리에이션 이름 없이 패밀리 이름만 붙은 게임(기본형) — 백엔드 응답의 `variation: null`과 같은 뜻
   */
  | { type: 'opening'; family: string; variation?: string | null }

/** 바리에이션 이름 없는 게임 묶음의 화면 이름 */
export const OPENING_BASE_LABEL = '기본형'

/** LNB 오프닝 선택 → 게임 목록 조회 파라미터 */
export function openingFilterOf(selection: LnbSelection): Pick<GameFilter, 'openingFamily' | 'openingVariation' | 'openingBase'> {
  if (selection.type !== 'opening') return {}
  if (selection.variation === undefined) return { openingFamily: selection.family }
  if (selection.variation === null) return { openingFamily: selection.family, openingBase: true }
  return { openingFamily: selection.family, openingVariation: selection.variation }
}

/** 목록 제목 조각: 모든 게임은 빈 배열, 폴더는 [이름], 오프닝은 [패밀리] 또는 [패밀리, 바리에이션] */
export function selectionTitleParts(selection: LnbSelection): string[] {
  switch (selection.type) {
    case 'all':
      return []
    case 'folder':
      return [selection.name]
    case 'opening':
      if (selection.variation === undefined) return [selection.family]
      return [selection.family, selection.variation ?? OPENING_BASE_LABEL]
  }
}

export const EMPTY_FILTERS: GameFilterValue = {}

export function hasActiveFilters(f: GameFilterValue): boolean {
  return Boolean(f.source || f.timeCategory || f.outcome || f.ratingBand)
}
