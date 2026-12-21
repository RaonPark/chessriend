import { describe, expect, it } from 'vitest'
import { OPENING_BASE_LABEL, gameFilterOf, hasActiveFilters, openingFilterOf, selectionTitleParts, timeModeOf } from '../gameFilters'

describe('openingFilterOf', () => {
  it('오프닝이 아니면 오프닝 파라미터가 없다', () => {
    expect(openingFilterOf({ type: 'all' })).toEqual({})
    expect(openingFilterOf({ type: 'folder', id: 'f1', name: '시실리안 연구' })).toEqual({})
  })

  it('바리에이션 없음 → 패밀리 전체', () => {
    expect(openingFilterOf({ type: 'opening', family: 'Italian Game' })).toEqual({ openingFamily: 'Italian Game' })
  })

  it('바리에이션 이름 → 그 바리에이션', () => {
    expect(openingFilterOf({ type: 'opening', family: 'Italian Game', variation: 'Two Knights Defense' })).toEqual({
      openingFamily: 'Italian Game',
      openingVariation: 'Two Knights Defense',
    })
  })

  it('variation null → 기본형', () => {
    expect(openingFilterOf({ type: 'opening', family: 'Sicilian Defense', variation: null })).toEqual({
      openingFamily: 'Sicilian Defense',
      openingBase: true,
    })
  })
})

describe('selectionTitleParts', () => {
  it('모든 게임은 [모든 게임], 폴더는 [내 폴더, 이름]', () => {
    expect(selectionTitleParts({ type: 'all' })).toEqual(['모든 게임'])
    expect(selectionTitleParts({ type: 'folder', id: 'f1', name: '시실리안 연구' })).toEqual(['내 폴더', '시실리안 연구'])
  })

  it('오프닝은 [오프닝별, 패밀리], 바리에이션을 고르면 바리에이션, 기본형이면 기본형을 덧붙인다', () => {
    expect(selectionTitleParts({ type: 'opening', family: 'Italian Game' })).toEqual(['오프닝별', 'Italian Game'])
    expect(selectionTitleParts({ type: 'opening', family: 'Italian Game', variation: 'Evans Gambit' })).toEqual([
      '오프닝별',
      'Italian Game',
      'Evans Gambit',
    ])
    expect(selectionTitleParts({ type: 'opening', family: 'Sicilian Defense', variation: null })).toEqual([
      '오프닝별',
      'Sicilian Defense',
      OPENING_BASE_LABEL,
    ])
  })
})

describe('gameFilterOf', () => {
  it('불릿 버튼은 울트라불릿까지 함께 조회한다', () => {
    expect(gameFilterOf({ timeModes: ['BULLET', 'RAPID'] }).timeCategories).toEqual(['BULLET', 'ULTRABULLET', 'RAPID'])
  })

  it('누른 시간 버튼이 없으면 시간 조건도 없다', () => {
    expect(gameFilterOf({ timeModes: [] }).timeCategories).toBeUndefined()
    expect(gameFilterOf({}).timeCategories).toBeUndefined()
  })

  it('분석한 게임만은 켰을 때만 보낸다', () => {
    expect(gameFilterOf({ analyzed: true }).analyzed).toBe(true)
    expect(gameFilterOf({ analyzed: false }).analyzed).toBeUndefined()
  })
})

describe('timeModeOf', () => {
  it('울트라불릿은 불릿 버튼, 기타는 버튼 없음', () => {
    expect(timeModeOf('ULTRABULLET')).toBe('BULLET')
    expect(timeModeOf('CORRESPONDENCE')).toBe('CORRESPONDENCE')
    expect(timeModeOf('OTHER')).toBeNull()
  })
})

describe('hasActiveFilters', () => {
  it('빈 시간 버튼·꺼진 분석 스위치는 필터가 아니다', () => {
    expect(hasActiveFilters({ timeModes: [], analyzed: false })).toBe(false)
    expect(hasActiveFilters({ timeModes: ['BLITZ'] })).toBe(true)
    expect(hasActiveFilters({ analyzed: true })).toBe(true)
  })
})
