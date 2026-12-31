import { describe, expect, it } from 'vitest'
import {
  createSession,
  hintSquare,
  isFinished,
  outcomeOf,
  parseUci,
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
    expect(s.step).toBe(FORK_SOLUTION.length)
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

  it('프로모션은 고른 기물까지 정답과 같아야 정답이다', () => {
    const fen = '8/P7/8/8/8/8/8/k5K1 w - - 0 1'
    const start = createSession(fen, ['a7a8n'], 'a2a1')

    const right = run(start, move('a7a8n'))
    expect(right.phase).toBe('solved')
    expect(right.fen.startsWith('N7/')).toBe(true)

    // 칸은 같지만 나이트가 아니라 퀸을 골랐다 → 고른 퀸이 보이고 틀린 수
    const wrong = run(start, move('a7a8q'))
    expect(wrong.phase).toBe('wrong')
    expect(wrong.fen.startsWith('Q7/')).toBe(true)
    expect(outcomeOf(wrong)).toBe('FAILED')
  })

  it('퀸·룩 어느 쪽으로 프로모션해도 체크메이트면 둘 다 정답이다', () => {
    const fen = '6k1/P4ppp/8/8/8/8/8/6K1 w - - 0 1'
    const start = createSession(fen, ['a7a8q'], 'h8g8')

    const queen = run(start, move('a7a8q'))
    expect(outcomeOf(queen)).toBe('SOLVED')

    const rook = run(start, move('a7a8r'))
    expect(rook.phase).toBe('solved')
    expect(outcomeOf(rook)).toBe('SOLVED')
    // 정답의 퀸이 아니라 실제로 고른 룩이 보드와 기보에 남는다
    expect(rook.fen.startsWith('R5k1/')).toBe(true)
    expect(rook.played).toEqual(['a7a8r'])

    // 메이트가 아닌 비숍은 틀린 수
    expect(run(start, move('a7a8b')).phase).toBe('wrong')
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

// 내 실수 퍼즐 (흑 차례, 실전 28...Bd6?): 최선 Kf5, 좋은 수 f6, 그 밖(Bd6·Kd7 …)은 실패
const MISTAKE_FEN = '8/1p3p2/p3k3/3pB3/1b1P2p1/6P1/PP3P2/5K2 b - - 2 28'
const mistakeSession = () => createSession(MISTAKE_FEN, ['e6f5'], 'f6e5', ['f7f6'])

describe('puzzleReducer — 내 실수 퍼즐 (한 수, 좋은 수)', () => {
  it('최선수를 두면 바로 solved, SOLVED', () => {
    const s = run(mistakeSession(), move('e6f5'))
    expect(s.phase).toBe('solved')
    expect(s.played).toEqual(['e6f5'])
    expect(outcomeOf(s)).toBe('SOLVED')
  })

  it('프로모션의 좋은 수도 기물까지 같아야 한다 — 룩이 좋은 수라고 나이트까지 봐주지 않는다', () => {
    const fen = '8/P7/8/8/8/8/8/k5K1 w - - 0 1'
    const start = createSession(fen, ['a7a8q'], 'a2a1', ['a7a8r'])

    expect(run(start, move('a7a8r')).phase).toBe('good')
    expect(run(start, move('a7a8n')).phase).toBe('wrong')
    expect(run(start, move('a7a8q')).phase).toBe('solved')
  })

  it('좋은 수는 실패가 아니다 — good 단계로 보여 주고, 되돌린 뒤에도 「더 좋은 수」 표시가 남는다', () => {
    const good = run(mistakeSession(), move('f7f6'))
    expect(good.phase).toBe('good')
    expect(good.failed).toBe(false)
    expect(good.betterMoveExists).toBe(true)
    expect(good.attempt).toEqual({ from: 'f7', to: 'f6', uci: 'f7f6', san: 'f6' })
    expect(good.wrongMove).toBeNull()
    expect(good.fen).not.toBe(MISTAKE_FEN)
    expect(good.played).toEqual([])
    expect(outcomeOf(good)).toBeNull()

    const reverted = puzzleReducer(good, { type: 'revertGood' })
    expect(reverted.phase).toBe('playing')
    expect(reverted.fen).toBe(MISTAKE_FEN)
    expect(reverted.attempt).toBeNull()
    expect(reverted.betterMoveExists).toBe(true)
    // 틀린 수 되돌리기로는 되돌리지 않는다
    expect(puzzleReducer(good, { type: 'revertWrong' })).toBe(good)
  })

  it('좋은 수 뒤 최선수를 찾으면 SOLVED 이고 「더 좋은 수」 표시는 사라진다', () => {
    const s = run(mistakeSession(), move('f7f6'), { type: 'revertGood' }, move('e6f5'))
    expect(s.phase).toBe('solved')
    expect(s.betterMoveExists).toBe(false)
    expect(outcomeOf(s)).toBe('SOLVED')
  })

  it('실전 수를 포함한 그 밖의 수는 틀림 → FAILED, 둔 수(SAN)를 잠깐 남긴다', () => {
    const played = run(mistakeSession(), move('b4d6'))
    expect(played.phase).toBe('wrong')
    expect(played.failed).toBe(true)
    expect(played.attempt).toEqual({ from: 'b4', to: 'd6', uci: 'b4d6', san: 'Bd6' })
    expect(outcomeOf(played)).toBe('FAILED')

    const other = run(mistakeSession(), move('e6d7'))
    expect(other.phase).toBe('wrong')
    expect(outcomeOf(other)).toBe('FAILED')

    const reverted = puzzleReducer(other, { type: 'revertWrong' })
    expect(reverted.attempt).toBeNull()
    expect(reverted.fen).toBe(MISTAKE_FEN)
  })

  it('좋은 수 뒤 틀린 수를 두면 「더 좋은 수」 대신 실패', () => {
    const s = run(mistakeSession(), move('f7f6'), { type: 'revertGood' }, move('e6d7'))
    expect(s.betterMoveExists).toBe(false)
    expect(outcomeOf(s)).toBe('FAILED')
  })

  it('최선수가 아니어도 체크메이트면 정답', () => {
    // 최선이 Ra7 이라 해도 Ra8# 은 메이트
    const fen = '6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1'
    const s = run(createSession(fen, ['a1a7'], 'g7g6', ['a1a6']), move('a1a8'))
    expect(s.phase).toBe('solved')
    expect(outcomeOf(s)).toBe('SOLVED')
  })

  it('좋은 수를 보는 중에도 정답 보기를 누를 수 있고, 틀리지 않았으니 REVEALED', () => {
    let s = run(mistakeSession(), move('f7f6'), { type: 'reveal' })
    expect(s.phase).toBe('revealing')
    expect(s.fen).toBe(MISTAKE_FEN)
    expect(s.attempt).toBeNull()
    expect(s.betterMoveExists).toBe(false)
    s = puzzleReducer(s, { type: 'revealStep' })
    expect(s.phase).toBe('revealed')
    expect(outcomeOf(s)).toBe('REVEALED')
  })

  it('다시 풀기는 좋은 수까지 처음 상태로', () => {
    const s = run(mistakeSession(), move('f7f6'), { type: 'revertGood' }, move('e6f5'), { type: 'reset' })
    expect(s).toEqual(mistakeSession())
  })

  it('전술 퍼즐(좋은 수 없음)은 그대로 — 정답 아닌 수는 모두 틀림', () => {
    const s = run(createSession(FORK_FEN, FORK_SOLUTION, 'f8e8'), move('d5f6'))
    expect(s.phase).toBe('wrong')
    expect(s.betterMoveExists).toBe(false)
  })
})
