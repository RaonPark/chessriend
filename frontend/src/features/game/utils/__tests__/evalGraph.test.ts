import { describe, it, expect } from 'vitest'
import { evalGraphPoints, formatEvalScore, whiteWinPercent } from '../evalGraph'

describe('whiteWinPercent', () => {
  it('0cp는 50%, 백이 좋으면 50%보다 크고 흑이 좋으면 작다', () => {
    expect(whiteWinPercent({ cp: 0, mate: null }, true)).toBe(50)
    expect(whiteWinPercent({ cp: 300, mate: null }, true)).toBeGreaterThan(70)
    expect(whiteWinPercent({ cp: -300, mate: null }, true)).toBeLessThan(30)
  })

  it('메이트는 끝단 — mate 0은 방금 둔 쪽이 이긴 것', () => {
    expect(whiteWinPercent({ cp: null, mate: 3 }, false)).toBe(100)
    expect(whiteWinPercent({ cp: null, mate: -2 }, true)).toBe(0)
    expect(whiteWinPercent({ cp: null, mate: 0 }, true)).toBe(100)
    expect(whiteWinPercent({ cp: null, mate: 0 }, false)).toBe(0)
  })
})

describe('evalGraphPoints', () => {
  it('분석된 수마다 수 직후의 백 승률과 분류를 준다', () => {
    const moves = [
      { number: 1, color: 'WHITE' as const, san: 'e4' },
      { number: 1, color: 'BLACK' as const, san: 'f6' },
    ]
    const analysis = {
      depth: 18,
      analyzedAt: '',
      evaluations: [
        { moveIndex: 1, evalBefore: { cp: 0, mate: null }, evalAfter: { cp: 200, mate: null }, cpLoss: 200, classification: 'mistake' as const },
        { moveIndex: 0, evalBefore: { cp: 0, mate: null }, evalAfter: { cp: 0, mate: null }, cpLoss: 0, classification: null },
      ],
    }
    const points = evalGraphPoints(analysis, moves)
    expect(points.map((p) => p.moveIndex)).toEqual([0, 1])
    expect(points[0].whitePercent).toBe(50)
    expect(points[1].whitePercent).toBeGreaterThan(60)
    expect(points[1].classification).toBe('mistake')
  })
})

describe('formatEvalScore', () => {
  it('백 관점 부호를 붙인다', () => {
    expect(formatEvalScore({ cp: 42, mate: null })).toBe('+0.4')
    expect(formatEvalScore({ cp: -227, mate: null })).toBe('−2.3')
    expect(formatEvalScore({ cp: -2, mate: null })).toBe('0.0')
    expect(formatEvalScore({ cp: null, mate: 3 })).toBe('M3')
    expect(formatEvalScore({ cp: null, mate: -2 })).toBe('−M2')
    expect(formatEvalScore({ cp: null, mate: 0 })).toBe('#')
  })
})
