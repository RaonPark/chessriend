import type { GameFilter, GameOutcomeFilter, GameSource, RatingBand, TimeCategory } from '../types/game'

/**
 * 목록의 시간 버튼 5개. 울트라불릿은 따로 버튼을 두지 않고 불릿에 묶는다 (2026-12-18 결정),
 * 기타(OTHER)는 버튼이 없다
 */
export type TimeMode = Extract<TimeCategory, 'BULLET' | 'BLITZ' | 'RAPID' | 'CLASSICAL' | 'CORRESPONDENCE'>

export const TIME_MODES: TimeMode[] = ['BULLET', 'BLITZ', 'RAPID', 'CLASSICAL', 'CORRESPONDENCE']

/** 시간 버튼 → 조회할 시간 분류 */
const TIME_MODE_CATEGORIES: Record<TimeMode, TimeCategory[]> = {
  BULLET: ['BULLET', 'ULTRABULLET'],
  BLITZ: ['BLITZ'],
  RAPID: ['RAPID'],
  CLASSICAL: ['CLASSICAL'],
  CORRESPONDENCE: ['CORRESPONDENCE'],
}

/** 시간 분류 → 그 분류를 그리는 버튼(아이콘). 기타는 없음 */
export function timeModeOf(category: string): TimeMode | null {
  if (category === 'ULTRABULLET') return 'BULLET'
  return (TIME_MODES as string[]).includes(category) ? (category as TimeMode) : null
}

/** 목록 필터 값 (페이지·LNB 선택 제외) */
export interface GameFilterValue {
  /** 결과 (소유자 관점) */
  outcome?: GameOutcomeFilter
  /** 눌린 시간 버튼 — 여러 개면 그중 하나 */
  timeModes?: TimeMode[]
  /** 엔진 분석을 저장한 게임만 */
  analyzed?: boolean
  source?: GameSource
  /** 상대 레이팅 구간 */
  ratingBand?: RatingBand
}

/** 필터 값 → 목록 조회 파라미터 */
export function gameFilterOf(value: GameFilterValue): Pick<GameFilter, 'outcome' | 'timeCategories' | 'analyzed' | 'source' | 'ratingBand'> {
  const timeCategories = (value.timeModes ?? []).flatMap((mode) => TIME_MODE_CATEGORIES[mode])
  return {
    outcome: value.outcome,
    timeCategories: timeCategories.length ? timeCategories : undefined,
    analyzed: value.analyzed || undefined,
    source: value.source,
    ratingBand: value.ratingBand,
  }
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

/** LNB 오프닝 선택 → 게임 목록·오프닝 머리판 조회 파라미터 */
export function openingFilterOf(selection: LnbSelection): Pick<GameFilter, 'openingFamily' | 'openingVariation' | 'openingBase'> {
  if (selection.type !== 'opening') return {}
  if (selection.variation === undefined) return { openingFamily: selection.family }
  if (selection.variation === null) return { openingFamily: selection.family, openingBase: true }
  return { openingFamily: selection.family, openingVariation: selection.variation }
}

/**
 * 목록 제목(빵부스러기): 모든 게임 / 내 폴더 › 이름 / 오프닝별 › 패밀리 [› 바리에이션].
 * 마지막 조각이 지금 보는 범위다
 */
export function selectionTitleParts(selection: LnbSelection): string[] {
  switch (selection.type) {
    case 'all':
      return ['모든 게임']
    case 'folder':
      return ['내 폴더', selection.name]
    case 'opening':
      if (selection.variation === undefined) return ['오프닝별', selection.family]
      return ['오프닝별', selection.family, selection.variation ?? OPENING_BASE_LABEL]
  }
}

export const EMPTY_FILTERS: GameFilterValue = {}

export function hasActiveFilters(f: GameFilterValue): boolean {
  return Boolean(f.outcome || f.timeModes?.length || f.analyzed || f.source || f.ratingBand)
}
