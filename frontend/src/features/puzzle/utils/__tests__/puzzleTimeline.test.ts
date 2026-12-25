import { describe, expect, it } from 'vitest'
import { appendAttempt, buildTimeline, mistakeAnswerLine, stepPly } from '../puzzleTimeline'

// 1.e4 e5 2.Nf3 Nc6 3.Bc4 Nd4?? 직후 — 백 차례
const HISTORY = ['e4', 'e5', 'Nf3', 'Nc6', 'Bc4', 'Nd4']
const PUZZLE_FEN = 'r1bqkbnr/pppp1ppp/8/4p3/2BnP3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4'

describe('buildTimeline', () => {
  it('게임 수순을 시작 포지션부터 재생하고, 마지막 수를 상대의 실수로 표시한다', () => {
    const timeline = buildTimeline({ history: HISTORY, fen: PUZZLE_FEN, lastMove: 'c6d4', played: [] })

    expect(timeline.map((p) => p.ply)).toEqual([0, 1, 2, 3, 4, 5])
    expect(timeline.map((p) => p.kind)).toEqual(['game', 'game', 'game', 'game', 'game', 'mistake'])
    expect(timeline[0]).toMatchObject({ san: 'e4', from: 'e2', to: 'e4' })
    expect(timeline[5]).toMatchObject({ san: 'Nd4', fen: PUZZLE_FEN, from: 'c6', to: 'd4' })
  })

  it('퍼즐에서 둔 수를 이어 붙인다 (퍼즐 시작 포지션부터 재생)', () => {
    const timeline = buildTimeline({ history: HISTORY, fen: PUZZLE_FEN, lastMove: 'c6d4', played: ['f3e5', 'd8g5'] })

    expect(timeline.slice(6)).toMatchObject([
      { ply: 6, san: 'Nxe5', kind: 'puzzle', from: 'f3', to: 'e5' },
      { ply: 7, san: 'Qg5', kind: 'puzzle', from: 'd8', to: 'g5' },
    ])
    expect(timeline[7].fen).not.toBeNull()
  })

  it('게임 수순을 재생하지 못하면 그 뒤 수는 포지션 없이 표시만 하고, 상대의 실수는 퍼즐 시작 포지션으로 둔다', () => {
    const timeline = buildTimeline({ history: ['Nd5', 'e5', 'Ke8'], fen: PUZZLE_FEN, lastMove: 'f8e8', played: [] })

    expect(timeline.map((p) => p.fen)).toEqual([null, null, PUZZLE_FEN])
    expect(timeline[2]).toMatchObject({ kind: 'mistake', from: 'f8', to: 'e8' })
  })
})

describe('stepPly', () => {
  it('포지션이 있는 칸만 건너 이동하고, 끝에서는 null', () => {
    const timeline = buildTimeline({ history: ['Nd5', 'e5', 'Ke8'], fen: PUZZLE_FEN, lastMove: 'f8e8', played: [] })
    expect(stepPly(timeline, 2, -1)).toBeNull()
    expect(stepPly(timeline, 2, 1)).toBeNull()

    const full = buildTimeline({ history: HISTORY, fen: PUZZLE_FEN, lastMove: 'c6d4', played: ['f3e5'] })
    expect(stepPly(full, 6, -1)).toBe(5)
    expect(stepPly(full, 0, -1)).toBeNull()
    expect(stepPly(full, 5, 1)).toBe(6)
  })
})

describe('mistakeAnswerLine', () => {
  const BEST_LINE = ['e6f5', 'f1e2', 'f5e4']

  it('최선수로 끝났으면(정답 보기 포함) 엔진 수순 전체', () => {
    expect(mistakeAnswerLine(BEST_LINE, ['e6f5'])).toEqual(BEST_LINE)
  })

  it('다른 메이트 수로 끝났거나 엔진 수순이 없으면 실제로 둔 수 그대로', () => {
    expect(mistakeAnswerLine(BEST_LINE, ['a1a8'])).toEqual(['a1a8'])
    expect(mistakeAnswerLine([], ['e6f5'])).toEqual(['e6f5'])
  })
})

describe('appendAttempt', () => {
  it('되돌리기 전의 수를 기보 끝에 종류와 함께 붙인다', () => {
    const timeline = buildTimeline({ history: HISTORY, fen: PUZZLE_FEN, lastMove: 'c6d4', played: [] })
    const next = appendAttempt(timeline, 6, { san: 'Nxd4', from: 'f3', to: 'd4', fen: 'x' }, 'tried')

    expect(next).toHaveLength(7)
    expect(next[6]).toEqual({ ply: 6, san: 'Nxd4', fen: 'x', from: 'f3', to: 'd4', kind: 'tried' })
    expect(timeline).toHaveLength(6)
  })
})
