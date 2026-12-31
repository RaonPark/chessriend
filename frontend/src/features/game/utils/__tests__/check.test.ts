import { describe, it, expect } from 'vitest'
import { CHECK_STYLE, checkedKingSquare } from '../check'

describe('checkedKingSquare', () => {
  it.each([
    ['흑 킹이 체크', 'rnbqkbnr/ppppp1pp/8/5p1Q/4P3/8/PPPP1PPP/RNB1KBNR b KQkq - 1 2', 'e8'],
    ['백 킹이 체크', 'rnb1kbnr/pppp1ppp/8/4p3/4PP1q/8/PPPP2PP/RNBQKBNR w KQkq - 1 3', 'e1'],
    ['더블 체크', '4k3/8/3N4/8/8/8/8/4R1K1 b - - 0 1', 'e8'],
    ['체크메이트', 'rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3', 'e1'],
  ])('%s이면 체크당한 킹의 칸을 준다', (_, fen, square) => {
    expect(checkedKingSquare(fen)).toBe(square)
  })

  it.each([
    ['시작 포지션', 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1'],
    ['스테일메이트', '7k/5Q2/6K1/8/8/8/8/8 b - - 0 1'],
    ['잘못된 FEN', 'invalid'],
    ['빈 문자열', ''],
  ])('%s이면 null', (_, fen) => {
    expect(checkedKingSquare(fen)).toBeNull()
  })
})

describe('CHECK_STYLE', () => {
  it('background 단축 속성을 쓰지 않는다 — 지울 때 칸의 backgroundColor 까지 지워지지 않게', () => {
    expect(CHECK_STYLE).not.toHaveProperty('background')
  })
})
