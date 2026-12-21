import { describe, it, expect } from 'vitest'
import { lastMoveSquares } from '../lastMove'

const START = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1'

describe('lastMoveSquares', () => {
  it('SAN을 출발·도착 칸으로 바꾼다', () => {
    expect(lastMoveSquares(START, 'Nf3')).toEqual({ from: 'g1', to: 'f3' })
  })

  it('둘 수 없는 수나 빈 입력은 null', () => {
    expect(lastMoveSquares(START, 'Qh5')).toBeNull()
    expect(lastMoveSquares(undefined, 'e4')).toBeNull()
    expect(lastMoveSquares(START, undefined)).toBeNull()
  })
})
