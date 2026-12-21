import { describe, it, expect } from 'vitest'
import { playedPosition, solutionPosition } from '../puzzleCompare'

// 1.e4 e5 2.Nf3 Nc6 뒤 백 차례
const FEN = 'r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3'

describe('playedPosition', () => {
  it('실전에서 둔 SAN을 두고 그 뒤 장면과 출발·도착 칸을 준다', () => {
    const position = playedPosition(FEN, 'Bb5')
    expect(position).toEqual({
      fen: 'r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3',
      from: 'f1',
      to: 'b5',
      san: 'Bb5',
      uci: 'f1b5',
    })
  })

  it('둘 수 없는 수면 null', () => {
    expect(playedPosition(FEN, 'Qh8')).toBeNull()
  })
})

describe('solutionPosition', () => {
  it('정답 첫 수(UCI)만 둔다', () => {
    const position = solutionPosition(FEN, ['f1c4', 'f8c5', 'c2c3'])
    expect(position?.san).toBe('Bc4')
    expect(position?.from).toBe('f1')
    expect(position?.to).toBe('c4')
  })

  it('정답이 비었거나 둘 수 없으면 null', () => {
    expect(solutionPosition(FEN, [])).toBeNull()
    expect(solutionPosition(FEN, ['a1a8'])).toBeNull()
  })
})
