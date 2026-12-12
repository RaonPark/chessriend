import { describe, expect, it } from 'vitest'
import { formatLine, formatScore } from '../puzzleFormat'

describe('formatLine', () => {
  it('흑으로 시작하면 첫 수는 "N...", 이후 백의 수에만 수번', () => {
    expect(formatLine(45, ['Qxd8+', 'Qxd8', 'Rxd8#'])).toBe('23...Qxd8+ 24.Qxd8 Rxd8#')
  })

  it('백으로 시작하면 백의 수마다 수번', () => {
    expect(formatLine(2, ['Nc7+', 'Ke7', 'Nxa8'])).toBe('2.Nc7+ Ke7 3.Nxa8')
  })

  it('한 수짜리', () => {
    expect(formatLine(0, ['e4'])).toBe('1.e4')
  })
})

describe('formatScore', () => {
  const cp = (value: number) => ({ cp: value, mate: null, mateWinner: null })
  const mate = (value: number, mateWinner: 'white' | 'black' | null = null) => ({ cp: null, mate: value, mateWinner })

  it('센티폰은 폰 단위 소수 한 자리, 부호를 붙인다', () => {
    expect(formatScore(cp(34))).toBe('+0.3')
    expect(formatScore(cp(-362))).toBe('-3.6')
    expect(formatScore(cp(0))).toBe('0.0')
  })

  it('메이트는 +M/-M, 메이트된 장면은 결과로', () => {
    expect(formatScore(mate(3))).toBe('+M3')
    expect(formatScore(mate(-2))).toBe('-M2')
    expect(formatScore(mate(0, 'white'))).toBe('1-0')
    expect(formatScore(mate(0, 'black'))).toBe('0-1')
  })

  it('점수가 없으면 빈 글자', () => {
    expect(formatScore({ cp: null, mate: null, mateWinner: null })).toBe('')
  })
})
