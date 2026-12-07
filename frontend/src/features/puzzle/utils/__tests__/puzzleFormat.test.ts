import { describe, expect, it } from 'vitest'
import { formatLine } from '../puzzleFormat'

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
