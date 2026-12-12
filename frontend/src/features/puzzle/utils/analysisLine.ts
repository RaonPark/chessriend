import { Chess } from 'chess.js'
import { parseUci, type SquarePair } from './puzzleSession'

/** 분석 보드의 수 하나 */
export interface AnalysisPly {
  uci: string
  san: string
  /** 이 수를 둔 뒤 포지션 */
  fen: string
  from: string
  to: string
}

/**
 * 사용자가 둔 수순 — 한 번에 하나만 둔다. 다른 곳에서 또 두면 새 수순으로 바뀐다.
 * start: 갈라져 나온 메인라인 위치 (-1 = 퍼즐 시작 장면, i = 메인라인 i번째 수 뒤).
 * start가 메인라인 마지막 수면 정답 뒤에 이어 둔 수다.
 */
export interface AnalysisVariation {
  start: number
  plies: AnalysisPly[]
}

/** 보고 있는 자리. index -1 = (main) 퍼즐 시작 장면 / (variation) 갈라진 장면 */
export interface AnalysisCursor {
  line: 'main' | 'variation'
  index: number
}

/** 분석 보드 수순 = 퍼즐 시작 장면 + 정답 수순(메인라인) + 사용자가 둔 수순 하나 */
export interface AnalysisLine {
  startFen: string
  mainline: AnalysisPly[]
  variation: AnalysisVariation | null
  cursor: AnalysisCursor
}

function play(fen: string, from: string, to: string, promotion?: string): AnalysisPly | null {
  const chess = new Chess(fen)
  try {
    const move = chess.move({ from, to, promotion })
    return { uci: move.from + move.to + (move.promotion ?? ''), san: move.san, fen: chess.fen(), from: move.from, to: move.to }
  } catch {
    return null
  }
}

/** 정답 수순을 메인라인으로 — 둘 수 없는 수가 나오면 그 앞까지. 커서는 정답 마지막 수 */
export function createAnalysisLine(startFen: string, solution: string[]): AnalysisLine {
  const mainline: AnalysisPly[] = []
  let fen = startFen
  for (const uci of solution) {
    const { from, to, promotion } = parseUci(uci)
    const ply = play(fen, from, to, promotion)
    if (!ply) break
    mainline.push(ply)
    fen = ply.fen
  }
  return { startFen, mainline, variation: null, cursor: { line: 'main', index: mainline.length - 1 } }
}

/** 커서 자리의 장면과 그 장면을 만든 수 (시작 장면이면 null) */
export function positionAt(line: AnalysisLine, cursor: AnalysisCursor = line.cursor): { fen: string; lastMove: SquarePair | null } {
  if (cursor.line === 'variation' && line.variation) {
    if (cursor.index >= 0) {
      const ply = line.variation.plies[cursor.index]
      return { fen: ply.fen, lastMove: { from: ply.from, to: ply.to } }
    }
    cursor = { line: 'main', index: line.variation.start }
  }
  if (cursor.index < 0) return { fen: line.startFen, lastMove: null }
  const ply = line.mainline[cursor.index]
  return { fen: ply.fen, lastMove: { from: ply.from, to: ply.to } }
}

/** 정답 뒤에 이어 둔 수순인지 (기보에서 정답 다음 줄로 이어 붙인다) */
export function isContinuation(line: AnalysisLine): boolean {
  return line.variation != null && line.variation.start === line.mainline.length - 1
}

/**
 * 보드에서 둔 수 — 둘 수 없으면 null.
 * 다음 수와 같으면 그 수로 넘어가고, 다르면 지금 자리에서 새 수순을 시작한다(이전 수순은 버림).
 */
export function playMove(line: AnalysisLine, from: string, to: string, promotion?: string): AnalysisLine | null {
  const ply = play(positionAt(line).fen, from, to, promotion)
  if (!ply) return null
  const { cursor, variation } = line

  if (cursor.line === 'main') {
    if (line.mainline[cursor.index + 1]?.uci === ply.uci) {
      return { ...line, cursor: { line: 'main', index: cursor.index + 1 } }
    }
    if (variation?.start === cursor.index && variation.plies[0]?.uci === ply.uci) {
      return { ...line, cursor: { line: 'variation', index: 0 } }
    }
    return { ...line, variation: { start: cursor.index, plies: [ply] }, cursor: { line: 'variation', index: 0 } }
  }

  if (!variation) return null
  if (variation.plies[cursor.index + 1]?.uci === ply.uci) {
    return { ...line, cursor: { line: 'variation', index: cursor.index + 1 } }
  }
  const plies = [...variation.plies.slice(0, cursor.index + 1), ply]
  return { ...line, variation: { ...variation, plies }, cursor: { line: 'variation', index: plies.length - 1 } }
}

/**
 * 한 수 앞/뒤. 메인라인에서는 정답 수순을 따라가고, 정답 끝에서 앞으로 가면 이어 둔 수순으로 들어간다.
 * 수순 첫 수에서 뒤로 가면 갈라진 장면(메인라인)으로 돌아간다. 더 갈 곳이 없으면 그대로.
 */
export function stepCursor(line: AnalysisLine, direction: -1 | 1): AnalysisLine {
  const { cursor, variation } = line
  let next: AnalysisCursor | null = null
  if (cursor.line === 'main') {
    if (direction < 0) {
      if (cursor.index >= 0) next = { line: 'main', index: cursor.index - 1 }
    } else if (cursor.index < line.mainline.length - 1) {
      next = { line: 'main', index: cursor.index + 1 }
    } else if (variation && isContinuation(line)) {
      next = { line: 'variation', index: 0 }
    }
  } else if (variation) {
    if (direction > 0) {
      if (cursor.index < variation.plies.length - 1) next = { line: 'variation', index: cursor.index + 1 }
    } else {
      next = cursor.index > 0 ? { line: 'variation', index: cursor.index - 1 } : { line: 'main', index: variation.start }
    }
  }
  return next ? { ...line, cursor: next } : line
}

/** 퍼즐 시작 장면으로 */
export function goToStart(line: AnalysisLine): AnalysisLine {
  return { ...line, cursor: { line: 'main', index: -1 } }
}

/** 지금 수순의 끝으로 — 사용자 수순 안이면 그 끝, 메인라인이면 정답 끝(이어 둔 수가 있으면 그 끝) */
export function goToEnd(line: AnalysisLine): AnalysisLine {
  const { variation } = line
  if (variation && (line.cursor.line === 'variation' || isContinuation(line))) {
    return { ...line, cursor: { line: 'variation', index: variation.plies.length - 1 } }
  }
  return { ...line, cursor: { line: 'main', index: line.mainline.length - 1 } }
}

export function selectCursor(line: AnalysisLine, cursor: AnalysisCursor): AnalysisLine {
  return { ...line, cursor }
}

/**
 * 커서 장면에서 다음에 둘 수의 ply (최선수 표기용).
 * @param mistakePly 상대 실수의 ply — 시작 장면 다음 수가 mistakePly + 1
 */
export function nextPlyAt(line: AnalysisLine, mistakePly: number): number {
  const { cursor, variation } = line
  if (cursor.line === 'variation' && variation) return mistakePly + 1 + variation.start + 1 + cursor.index + 1
  return mistakePly + 1 + cursor.index + 1
}

/** 퍼즐 수순의 장면들 — 시작 장면 + 정답 수마다. 분석 보드가 먼저 차례로 평가한다 */
export function mainlineFens(line: AnalysisLine): string[] {
  return [line.startFen, ...line.mainline.map((p) => p.fen)]
}

/** 기보 칸 하나 */
export interface AnalysisCell {
  /** 게임 전체 기준 ply (0 = 백의 첫 수) */
  ply: number
  san: string
  /** 이 수를 둔 뒤 장면 — 평가를 찾는 키 */
  fen: string
  /** mistake = 상대의 실수, puzzle = 정답 수, mine = 내가 둔 수 */
  kind: 'mistake' | 'puzzle' | 'mine'
  cursor: AnalysisCursor
}

export type AnalysisRow =
  | { type: 'moves'; moveNumber: number; white: AnalysisCell | null; black: AnalysisCell | null }
  | { type: 'variation'; cells: AnalysisCell[] }

/**
 * 기보 줄 — 상대의 실수부터. 2칸(백·흑) 줄로 묶고, 정답 뒤에 이어 둔 수는 같은 줄에 이어 붙인다.
 * 정답 중간에서 갈라진 수순은 갈라진 수가 있는 줄 바로 아래 한 줄로 둔다.
 *
 * @param mistake 상대의 실수 (SAN) — 시작 장면을 만든 수
 * @param mistakePly 상대 실수의 ply (= 퍼즐 moveIndex − 1)
 */
export function buildAnalysisRows(line: AnalysisLine, mistake: string, mistakePly: number): AnalysisRow[] {
  const cells: AnalysisCell[] = [
    { ply: mistakePly, san: mistake, fen: line.startFen, kind: 'mistake', cursor: { line: 'main', index: -1 } },
    ...line.mainline.map((p, i): AnalysisCell => ({
      ply: mistakePly + 1 + i, san: p.san, fen: p.fen, kind: 'puzzle', cursor: { line: 'main', index: i },
    })),
  ]
  const { variation } = line
  const variationCells = (variation?.plies ?? []).map((p, j): AnalysisCell => ({
    ply: mistakePly + 1 + (variation?.start ?? 0) + 1 + j, san: p.san, fen: p.fen, kind: 'mine', cursor: { line: 'variation', index: j },
  }))
  if (isContinuation(line)) cells.push(...variationCells)

  const rows: AnalysisRow[] = []
  for (const cell of cells) {
    const moveNumber = Math.floor(cell.ply / 2) + 1
    const isWhite = cell.ply % 2 === 0
    const last = rows[rows.length - 1]
    if (!isWhite && last?.type === 'moves' && last.moveNumber === moveNumber && last.black == null) {
      last.black = cell
    } else {
      rows.push({ type: 'moves', moveNumber, white: isWhite ? cell : null, black: isWhite ? null : cell })
    }
  }

  // 정답 중간에서 갈라진 수순: 갈라진 수(메인라인 start, 시작 장면이면 상대 실수)가 있는 줄 바로 아래
  if (variation && variationCells.length > 0 && !isContinuation(line)) {
    const branchPly = mistakePly + 1 + variation.start
    const at = rows.findIndex((r) => r.type === 'moves' && (r.white?.ply === branchPly || r.black?.ply === branchPly))
    rows.splice(at + 1, 0, { type: 'variation', cells: variationCells })
  }
  return rows
}
