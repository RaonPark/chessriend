import { Chess } from 'chess.js'
import { parseUci } from './puzzleSession'

/** 기보 한 칸 (한 ply) */
export interface TimelinePly {
  /** 게임 전체 기준 0-based ply */
  ply: number
  san: string
  /** 이 수를 둔 뒤 포지션. 재생하지 못했으면 null (그 수로는 이동 불가) */
  fen: string | null
  /** 이 수의 출발·도착 칸 (보드 강조) */
  from: string | null
  to: string | null
  /**
   * - game: 퍼즐 전의 게임 수
   * - mistake: 상대의 실수 (퍼즐 시작 직전 수)
   * - puzzle: 퍼즐에서 둔 수 (내 수·상대 응수)
   */
  kind: 'game' | 'mistake' | 'puzzle'
}

interface TimelineInput {
  /** 퍼즐 순간까지의 게임 수순 (SAN, 마지막이 상대의 실수) */
  history: string[]
  /** 퍼즐 시작 포지션 (상대 실수 직후) */
  fen: string
  /** 상대의 실수 (UCI) */
  lastMove: string
  /** 퍼즐에서 보드에 실제로 둔 수 (UCI) */
  played: string[]
}

/**
 * 기보 = 게임 수순(시작 포지션부터 재생) + 퍼즐에서 둔 수(퍼즐 시작 포지션부터 재생).
 * 게임 수순을 재생하지 못하면(예상 밖 데이터) 그 뒤 게임 수는 포지션 없이 표시만 한다.
 * 상대의 실수 칸은 재생과 무관하게 퍼즐 시작 포지션으로 이동할 수 있다.
 */
export function buildTimeline({ history, fen, lastMove, played }: TimelineInput): TimelinePly[] {
  const timeline: TimelinePly[] = []

  const game = new Chess()
  let replaying = true
  history.forEach((san, ply) => {
    const isMistake = ply === history.length - 1
    let entry: TimelinePly = { ply, san, fen: null, from: null, to: null, kind: isMistake ? 'mistake' : 'game' }
    if (replaying) {
      try {
        const move = game.move(san)
        entry = { ...entry, fen: game.fen(), from: move.from, to: move.to }
      } catch {
        replaying = false
      }
    }
    if (isMistake) {
      // 퍼즐 시작 포지션은 이미 알고 있다
      const { from, to } = parseUci(lastMove)
      entry = { ...entry, fen, from, to }
    }
    timeline.push(entry)
  })

  const board = new Chess(fen)
  for (const [k, uci] of played.entries()) {
    const { from, to, promotion } = parseUci(uci)
    try {
      const move = board.move({ from, to, promotion })
      timeline.push({ ply: history.length + k, san: move.san, fen: board.fen(), from, to, kind: 'puzzle' })
    } catch {
      break
    }
  }
  return timeline
}

/** 현재 칸에서 이전/다음으로 이동할 수 있는 ply (포지션이 있는 칸만). 없으면 null */
export function stepPly(timeline: TimelinePly[], current: number, direction: -1 | 1): number | null {
  const navigable = timeline.filter((p) => p.fen != null).map((p) => p.ply)
  const candidates = direction < 0 ? navigable.filter((p) => p < current).reverse() : navigable.filter((p) => p > current)
  return candidates[0] ?? null
}
