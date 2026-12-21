import { describe, it, expect } from 'vitest'
import { materialFromFen } from '../material'

describe('materialFromFen', () => {
  it('시작 포지션에서는 잡은 기물도 점수 차이도 없다', () => {
    const { white, black } = materialFromFen('rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1')
    expect(white).toEqual({ captured: [], lead: 0 })
    expect(black).toEqual({ captured: [], lead: 0 })
  })

  it('모자란 상대 기물을 값이 큰 순으로 세고, 앞선 쪽에만 점수 차이를 준다', () => {
    // 백: K R B N + 폰 6 (23점) / 흑: K R B N + 폰 7 (24점)
    const { white, black } = materialFromFen('3kr3/1pp2p2/p1p4p/3n2p1/1b1P4/2N3BP/PP3PP1/4RK2 w - - 0 21')
    expect(white.captured).toEqual(['q', 'r', 'b', 'n', 'p'])
    expect(black.captured).toEqual(['q', 'r', 'b', 'n', 'p', 'p'])
    expect(white.lead).toBe(0)
    expect(black.lead).toBe(1)
  })

  it('승급으로 퀸이 늘어도 잡은 기물 수가 음수가 되지 않는다', () => {
    // 백 퀸 2개 (폰 하나가 승급) — 흑이 잡은 것은 폰이 아니라 "모자란 폰" 1개로만 보인다
    const { white, black } = materialFromFen('4k3/8/8/8/8/8/PPPPPPP1/RNBQKBNQ w - - 0 1')
    expect(black.captured).toEqual(['r', 'p'])
    expect(white.lead).toBeGreaterThan(0)
  })
})
