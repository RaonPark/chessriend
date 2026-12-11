import { describe, expect, it } from 'vitest'
import { OPENING_BASE_LABEL, openingFilterOf, selectionTitleParts } from '../gameFilters'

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
  it('모든 게임은 빈 배열, 폴더는 폴더 이름', () => {
    expect(selectionTitleParts({ type: 'all' })).toEqual([])
    expect(selectionTitleParts({ type: 'folder', id: 'f1', name: '시실리안 연구' })).toEqual(['시실리안 연구'])
  })

  it('오프닝은 패밀리, 바리에이션을 고르면 [패밀리, 바리에이션], 기본형이면 [패밀리, 기본형]', () => {
    expect(selectionTitleParts({ type: 'opening', family: 'Italian Game' })).toEqual(['Italian Game'])
    expect(selectionTitleParts({ type: 'opening', family: 'Italian Game', variation: 'Evans Gambit' })).toEqual([
      'Italian Game',
      'Evans Gambit',
    ])
    expect(selectionTitleParts({ type: 'opening', family: 'Sicilian Defense', variation: null })).toEqual([
      'Sicilian Defense',
      OPENING_BASE_LABEL,
    ])
  })
})
