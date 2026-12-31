import { describe, it, expect } from 'vitest'
import { MOVE_MARKS, MOVE_SYMBOLS } from '../moveSymbols'

describe('MOVE_SYMBOLS', () => {
  it('기보 표기 기호', () => {
    expect(MOVE_SYMBOLS.brilliant.symbol).toBe('!!')
    expect(MOVE_SYMBOLS.blunder.symbol).toBe('??')
    expect(MOVE_SYMBOLS.mistake.symbol).toBe('?')
    expect(MOVE_SYMBOLS.inaccuracy.symbol).toBe('?!')
  })

  it('딱지로 그리는 종류는 엔진 분류 다섯 가지와 사용자가 붙이는 !?', () => {
    expect(Object.entries(MOVE_MARKS).map(([kind, { symbol, koLabel }]) => [kind, symbol, koLabel])).toEqual([
      ['brilliant', '!!', '탁월수'],
      ['only', '!', '유일수'],
      ['blunder', '??', '블런더'],
      ['mistake', '?', '실수'],
      ['inaccuracy', '?!', '부정확한 수'],
      ['interesting', '!?', '흥미로운 수'],
    ])
  })
})
