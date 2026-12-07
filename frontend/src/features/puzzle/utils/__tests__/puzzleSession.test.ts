import { describe, expect, it } from 'vitest'
import {
  createSession,
  hintSquare,
  isFinished,
  outcomeOf,
  parseUci,
  playerProgress,
  puzzleReducer,
  solutionToSan,
  type PuzzleAction,
  type PuzzleSession,
} from '../puzzleSession'

// 흑 ...Qd5?? 직후: Qxd8+ Qxd8 Rxd8# (X-ray)
const XRAY_FEN = '3r2k1/5ppp/8/Q2q4/8/8/5PPP/3R2K1 w - - 1 2'
const XRAY_SOLUTION = ['a5d8', 'd5d8', 'd1d8']

// 흑 ...Ke8?? 직후: Nc7+ Ke7 Nxa8 (포크)
const FORK_FEN = 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2'
const FORK_SOLUTION = ['d5c7', 'e8e7', 'c7a8']

function run(state: PuzzleSession, ...actions: PuzzleAction[]): PuzzleSession {
  return actions.reduce(puzzleReducer, state)
}

const move = (uci: string): PuzzleAction => {
  const { from, to, promotion } = parseUci(uci)
  return { type: 'move', from, to, promotion }
}

describe('parseUci', () => {
  it('출발·도착 칸과 프로모션 기물을 나눈다', () => {
    expect(parseUci('e2e4')).toEqual({ from: 'e2', to: 'e4', promotion: undefined })
    expect(parseUci('a7a8q')).toEqual({ from: 'a7', to: 'a8', promotion: 'q' })
  })
})

describe('createSession', () => {
  it('시작 포지션에서 상대의 실수를 강조하며 내 차례로 시작한다', () => {
    const s = createSession(FORK_FEN, FORK_SOLUTION, 'f8e8')
    expect(s.phase).toBe('playing')
    expect(s.fen).toBe(FORK_FEN)
    expect(s.step).toBe(0)
    expect(s.lastMove).toEqual({ from: 'f8', to: 'e8' })
    expect(s.failed).toBe(false)
    expect(s.played).toEqual([])
    expect(outcomeOf(s)).toBeNull()
  })
})

describe('puzzleReducer', () => {
  it('정답을 두면 상대 응수를 기다리고, 응수 뒤 다시 내 차례', () => {
    const afterMine = run(createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'), move('d5c7'))
    expect(afterMine.phase).toBe('opponent')
    expect(afterMine.step).toBe(1)
    expect(afterMine.lastMove).toEqual({ from: 'd5', to: 'c7' })

    const afterReply = puzzleReducer(afterMine, { type: 'opponentReply' })
    expect(afterReply.phase).toBe('playing')
    expect(afterReply.step).toBe(2)
    expect(afterReply.lastMove).toEqual({ from: 'e8', to: 'e7' })
  })

  it('마지막 정답까지 두면 solved', () => {
    const s = run(
      createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'),
      move('d5c7'),
      { type: 'opponentReply' },
      move('c7a8'),
    )
    expect(s.phase).toBe('solved')
    expect(isFinished(s.phase)).toBe(true)
    expect(playerProgress(s)).toEqual({ done: 2, total: 2 })
    expect(s.played).toEqual(FORK_SOLUTION)
    expect(outcomeOf(s)).toBe('SOLVED')
  })

  it('틀린 수는 잠깐 보여주고 되돌리며, 그 순간 실패로 확정된다', () => {
    const wrong = run(createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'), move('d5f6'))
    expect(wrong.phase).toBe('wrong')
    expect(wrong.wrongMove).toEqual({ from: 'd5', to: 'f6' })
    expect(wrong.fen).not.toBe(FORK_FEN)
    expect(wrong.failed).toBe(true)
    expect(outcomeOf(wrong)).toBe('FAILED')
    // 틀린 수는 둔 수로 남기지 않는다
    expect(wrong.played).toEqual([])

    const reverted = puzzleReducer(wrong, { type: 'revertWrong' })
    expect(reverted.phase).toBe('playing')
    expect(reverted.fen).toBe(FORK_FEN)
    expect(reverted.wrongMove).toBeNull()
    expect(reverted.failed).toBe(true)
  })

  it('한 번 틀리면 끝까지 정답을 찾아도 실패다 (리체스 방식)', () => {
    const s = run(
      createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'),
      move('d5f6'),
      { type: 'revertWrong' },
      move('d5c7'),
      { type: 'opponentReply' },
      move('c7a8'),
    )
    expect(s.phase).toBe('solved')
    expect(outcomeOf(s)).toBe('FAILED')
  })

  it('힌트를 써도 틀리지 않으면 정답이고 힌트 사용이 남는다', () => {
    const s = run(
      createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'),
      { type: 'hint' },
      move('d5c7'),
      { type: 'opponentReply' },
      move('c7a8'),
    )
    expect(outcomeOf(s)).toBe('SOLVED')
    expect(s.hintUsed).toBe(true)
  })

  it('불법 수와 내 차례가 아닐 때의 수는 무시한다', () => {
    const start = createSession(FORK_FEN, FORK_SOLUTION, 'f8e8')
    expect(puzzleReducer(start, move('d5d7'))).toBe(start)

    const waiting = run(start, move('d5c7'))
    expect(puzzleReducer(waiting, move('g1g2'))).toBe(waiting)
  })

  it('정답과 다른 수라도 체크메이트면 정답으로 끝난다', () => {
    // Re8# 이 정답이지만 Ra8# 도 메이트
    const fen = '6k1/5ppp/8/8/8/8/5PPP/R3R1K1 w - - 0 1'
    const s = run(createSession(fen, ['e1e8'], 'g7g6'), move('a1a8'))
    expect(s.phase).toBe('solved')
    expect(outcomeOf(s)).toBe('SOLVED')
    // 기보에는 실제로 둔 메이트 수가 남는다
    expect(s.played).toEqual(['a1a8'])
  })

  it('메이트로 끝나는 정답 라인을 끝까지 둔다', () => {
    const s = run(
      createSession(XRAY_FEN, XRAY_SOLUTION, 'c6d5'),
      move('a5d8'),
      { type: 'opponentReply' },
      move('d1d8'),
    )
    expect(s.phase).toBe('solved')
  })

  it('프로모션은 출발·도착 칸이 같으면 정답이고, 정답의 기물로 승격한다', () => {
    const fen = '8/P7/8/8/8/8/8/k5K1 w - - 0 1'
    // 자동 퀸 승격으로 뒀지만 정답은 나이트 승격
    const s = run(createSession(fen, ['a7a8n'], 'a2a1'), move('a7a8q'))
    expect(s.phase).toBe('solved')
    expect(s.fen.startsWith('N7/')).toBe(true)
  })

  it('힌트는 지금 둘 정답 수의 출발 칸을 알려준다', () => {
    const start = createSession(FORK_FEN, FORK_SOLUTION, 'f8e8')
    expect(hintSquare(start)).toBeNull()

    const hinted = puzzleReducer(start, { type: 'hint' })
    expect(hinted.hintUsed).toBe(true)
    expect(hintSquare(hinted)).toBe('d5')
  })

  it('정답 보기는 남은 정답을 한 수씩 재생해 revealed 로 끝난다 (틀린 수 중이면 되돌린 뒤)', () => {
    const wrong = run(createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'), move('d5f6'))
    let s = puzzleReducer(wrong, { type: 'reveal' })
    expect(s.phase).toBe('revealing')
    expect(s.fen).toBe(FORK_FEN)

    s = run(s, { type: 'revealStep' }, { type: 'revealStep' })
    expect(s.phase).toBe('revealing')
    expect(s.step).toBe(2)

    s = puzzleReducer(s, { type: 'revealStep' })
    expect(s.phase).toBe('revealed')
    expect(s.lastMove).toEqual({ from: 'c7', to: 'a8' })
    expect(s.played).toEqual(FORK_SOLUTION)
    // 틀린 뒤 정답을 봤으니 실패
    expect(outcomeOf(s)).toBe('FAILED')
  })

  it('틀리지 않고 정답을 보면 REVEALED', () => {
    const s = puzzleReducer(createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'), { type: 'reveal' })
    expect(outcomeOf(s)).toBe('REVEALED')
  })

  it('다시 풀기는 처음 상태로 돌린다', () => {
    const solved = run(
      createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'),
      move('d5f6'),
      { type: 'revertWrong' },
      move('d5c7'),
      { type: 'opponentReply' },
      move('c7a8'),
    )
    const reset = puzzleReducer(solved, { type: 'reset' })
    expect(reset).toEqual(createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'))
  })
})

describe('solutionToSan', () => {
  it('정답 UCI 를 SAN 으로 바꾼다', () => {
    expect(solutionToSan(XRAY_FEN, XRAY_SOLUTION)).toEqual(['Qxd8+', 'Qxd8', 'Rxd8#'])
  })

  it('재생할 수 없는 수는 UCI 그대로', () => {
    expect(solutionToSan(FORK_FEN, ['d5c7', 'a1a2'])).toEqual(['Nc7+', 'a1a2'])
  })
})
