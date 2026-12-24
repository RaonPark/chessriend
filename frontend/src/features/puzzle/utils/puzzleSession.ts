import { Chess, type Square } from 'chess.js'
import type { PuzzleOutcome } from '../types/puzzle'

/**
 * 퍼즐 진행 단계
 * - playing: 내 차례, 수를 기다림
 * - opponent: 정답을 둠 → 잠시 뒤 상대 응수(opponentReply)
 * - wrong: 틀린 수를 보여주는 중 → 잠시 뒤 되돌림(revertWrong). 첫 오답에서 퍼즐은 실패로 확정되고, 계속 찾을 수는 있다
 * - good: 정답은 아니지만 실패로 치지 않는 수(goodMoves)를 보여주는 중 → 잠시 뒤 되돌림(revertGood). 내 실수 퍼즐만
 * - solved: 끝까지 둠 (틀린 적이 있으면 결과는 실패)
 * - revealing: "정답 보기" — 남은 정답을 한 수씩 재생(revealStep)
 * - revealed: 정답 재생 끝
 */
export type PuzzlePhase = 'playing' | 'opponent' | 'wrong' | 'good' | 'solved' | 'revealing' | 'revealed'

export interface SquarePair {
  from: string
  to: string
}

/** 정답 수열 밖에서 방금 둔 수 (wrong·good 단계에서 잠깐 보여준다) */
export interface AttemptedMove extends SquarePair {
  uci: string
  san: string
}

export interface PuzzleSession {
  startFen: string
  /** 정답 UCI 수열. 짝수 인덱스 = 내 수 */
  solution: string[]
  /** 퍼즐 시작 시 강조할 상대의 실수 (UCI) */
  initialLastMove: string
  /** 보드에 보이는 포지션 */
  fen: string
  /** 정답 기준 현재 포지션 (틀린 수를 되돌릴 곳) */
  stepFen: string
  /** 다음에 둘 정답 수의 인덱스 */
  step: number
  phase: PuzzlePhase
  /** 마지막으로 둔 수 강조 */
  lastMove: SquarePair | null
  /** 틀린 수 강조 (wrong 단계) */
  wrongMove: SquarePair | null
  /** 한 번이라도 틀렸는지 — 한 번에 풀어야만 정답이라, 틀리면 끝까지 찾아도 실패 */
  failed: boolean
  hintUsed: boolean
  /** 퍼즐 시작부터 보드에 실제로 둔 수 (UCI). 다른 메이트 수로 끝낼 수 있어 정답 수열과 다를 수 있다 */
  played: string[]
  /** 첫 수로 두면 실패가 아니라 「더 좋은 수가 있습니다」 뒤 되돌리는 수 (UCI). 전술 퍼즐은 빈 배열 */
  goodMoves: string[]
  /** 정답 수열 밖에서 방금 둔 수 — wrong·good 단계 동안만 */
  attempt: AttemptedMove | null
  /** 좋은 수(goodMoves)를 둔 뒤 다음 수를 둘 때까지 — 「더 좋은 수가 있습니다」 */
  betterMoveExists: boolean
}


export type PuzzleAction =
  | { type: 'move'; from: string; to: string; promotion?: string }
  | { type: 'opponentReply' }
  | { type: 'revertWrong' }
  | { type: 'revertGood' }
  | { type: 'hint' }
  | { type: 'reveal' }
  | { type: 'revealStep' }
  | { type: 'reset' }

/** "e7e8q" → { from: e7, to: e8, promotion: q } */
export function parseUci(uci: string): SquarePair & { promotion?: string } {
  return { from: uci.slice(0, 2), to: uci.slice(2, 4), promotion: uci.length > 4 ? uci[4] : undefined }
}

/** 수를 둔 뒤 FEN·SAN. 불법 수면 null */
export function applyMove(fen: string, from: string, to: string, promotion?: string): { fen: string; san: string; isCheckmate: boolean } | null {
  try {
    const chess = new Chess(fen)
    const move = chess.move({ from, to, promotion })
    return { fen: chess.fen(), san: move.san, isCheckmate: chess.isCheckmate() }
  } catch {
    return null
  }
}

/** 정답 UCI 수열 → SAN 수열 (재생 불가한 수부터는 UCI 그대로) */
export function solutionToSan(fen: string, solution: string[]): string[] {
  const chess = new Chess(fen)
  return solution.map((uci) => {
    try {
      const { from, to, promotion } = parseUci(uci)
      return chess.move({ from, to, promotion }).san
    } catch {
      return uci
    }
  })
}

/** @param goodMoves 첫 수로 두면 되돌려 다시 찾게 하는 수 (내 실수 퍼즐) */
export function createSession(startFen: string, solution: string[], initialLastMove: string, goodMoves: string[] = []): PuzzleSession {
  const last = parseUci(initialLastMove)
  return {
    startFen,
    solution,
    initialLastMove,
    fen: startFen,
    stepFen: startFen,
    step: 0,
    phase: 'playing',
    lastMove: { from: last.from, to: last.to },
    wrongMove: null,
    failed: false,
    hintUsed: false,
    played: [],
    goodMoves,
    attempt: null,
    betterMoveExists: false,
  }
}

/** 현재 단계의 정답 수를 둔 상태 (상대 응수·정답 재생 공용) */
function playSolutionStep(state: PuzzleSession): PuzzleSession {
  const expected = parseUci(state.solution[state.step])
  const result = applyMove(state.stepFen, expected.from, expected.to, expected.promotion)
  if (!result) return { ...state, phase: 'revealed' }
  return {
    ...state,
    fen: result.fen,
    stepFen: result.fen,
    step: state.step + 1,
    lastMove: { from: expected.from, to: expected.to },
    wrongMove: null,
    played: [...state.played, state.solution[state.step]],
  }
}

/**
 * 내 수 판정:
 * - 정답과 출발·도착 칸이 같으면 정답 (프로모션은 정답의 기물로 둔다 — 자동 퀸 승격과 달라도 인정)
 * - 다른 수라도 체크메이트면 정답이고 퍼즐 끝 (메이트는 여러 개일 수 있다)
 * - 첫 수가 goodMoves 면 실패가 아니다 → 「더 좋은 수가 있습니다」, 되돌린 뒤 다시 찾는다
 * - 불법 수는 무시, 그 외는 틀림 → 실패 확정(failed), 되돌린 뒤 계속 찾을 수 있다
 */
function handleMove(state: PuzzleSession, from: string, to: string, promotion?: string): PuzzleSession {
  if (state.phase !== 'playing') return state
  const expected = parseUci(state.solution[state.step])

  if (from === expected.from && to === expected.to) {
    const result = applyMove(state.stepFen, expected.from, expected.to, expected.promotion)
    if (!result) return state
    const step = state.step + 1
    const finished = step >= state.solution.length || result.isCheckmate
    return {
      ...state,
      fen: result.fen,
      stepFen: result.fen,
      step,
      phase: finished ? 'solved' : 'opponent',
      lastMove: { from, to },
      wrongMove: null,
      played: [...state.played, state.solution[state.step]],
      attempt: null,
      betterMoveExists: false,
    }
  }

  const attempted = applyMove(state.stepFen, from, to, promotion)
  if (!attempted) return state
  const uci = `${from}${to}${attemptedPromotion(state.stepFen, from, to, promotion)}`
  if (attempted.isCheckmate) {
    return {
      ...state,
      fen: attempted.fen,
      stepFen: attempted.fen,
      step: state.solution.length,
      phase: 'solved',
      lastMove: { from, to },
      wrongMove: null,
      played: [...state.played, uci],
      attempt: null,
      betterMoveExists: false,
    }
  }
  const attempt: AttemptedMove = { from, to, uci, san: attempted.san }
  if (state.step === 0 && state.goodMoves.some((good) => good.slice(0, 4) === `${from}${to}`)) {
    return { ...state, fen: attempted.fen, phase: 'good', attempt, betterMoveExists: true }
  }
  return {
    ...state,
    fen: attempted.fen,
    phase: 'wrong',
    wrongMove: { from, to },
    failed: true,
    attempt,
    betterMoveExists: false,
  }
}

export function puzzleReducer(state: PuzzleSession, action: PuzzleAction): PuzzleSession {
  switch (action.type) {
    case 'move':
      return handleMove(state, action.from, action.to, action.promotion)

    case 'opponentReply': {
      if (state.phase !== 'opponent') return state
      const next = playSolutionStep(state)
      return next.phase === 'revealed' ? next : { ...next, phase: 'playing' }
    }

    case 'revertWrong':
      if (state.phase !== 'wrong') return state
      return { ...state, fen: state.stepFen, phase: 'playing', wrongMove: null, attempt: null }

    // 「더 좋은 수가 있습니다」는 다음 수를 둘 때까지 남긴다
    case 'revertGood':
      if (state.phase !== 'good') return state
      return { ...state, fen: state.stepFen, phase: 'playing', attempt: null }

    case 'hint':
      if (state.phase !== 'playing') return state
      return { ...state, hintUsed: true }

    case 'reveal':
      if (state.phase !== 'playing' && state.phase !== 'wrong' && state.phase !== 'good' && state.phase !== 'opponent') return state
      return { ...state, fen: state.stepFen, phase: 'revealing', wrongMove: null, attempt: null, betterMoveExists: false }

    case 'revealStep': {
      if (state.phase !== 'revealing') return state
      if (state.step >= state.solution.length) return { ...state, phase: 'revealed' }
      const next = playSolutionStep(state)
      if (next.phase === 'revealed') return next
      return next.step >= next.solution.length ? { ...next, phase: 'revealed' } : next
    }

    case 'reset':
      return createSession(state.startFen, state.solution, state.initialLastMove, state.goodMoves)
  }
}

/** 지금 둬야 할 정답 수의 출발 칸 (힌트) */
export function hintSquare(state: PuzzleSession): string | null {
  if (!state.hintUsed || state.phase !== 'playing') return null
  const uci = state.solution[state.step]
  return uci ? parseUci(uci).from : null
}

export function isFinished(phase: PuzzlePhase): boolean {
  return phase === 'solved' || phase === 'revealed'
}

/**
 * 결과가 정해졌으면 그 결과, 아니면 null.
 * 첫 오답에서 실패로 확정되고(이후 정답을 찾거나 정답을 봐도 실패), 틀리지 않고 정답을 보면 REVEALED, 끝까지 맞히면 SOLVED.
 * 좋은 수(goodMoves)는 틀린 수가 아니라서 그 뒤 정답을 찾으면 SOLVED 다.
 */
export function outcomeOf(state: PuzzleSession): PuzzleOutcome | null {
  if (state.failed) return 'FAILED'
  if (state.phase === 'revealing' || state.phase === 'revealed') return 'REVEALED'
  if (state.phase === 'solved') return 'SOLVED'
  return null
}

/** 폰이 끝 랭크에 닿는 수면 승급 기물(없으면 퀸), 아니면 '' — 실제로 둔 수를 UCI 로 남길 때 */
function attemptedPromotion(fen: string, from: string, to: string, promotion?: string): string {
  try {
    const piece = new Chess(fen).get(from as Square)
    const lastRank = to[1] === '8' || to[1] === '1'
    return piece?.type === 'p' && lastRank ? (promotion ?? 'q') : ''
  } catch {
    return ''
  }
}
