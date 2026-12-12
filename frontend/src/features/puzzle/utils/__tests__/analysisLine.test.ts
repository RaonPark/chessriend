import { describe, expect, it } from 'vitest'
import {
  buildAnalysisRows,
  createAnalysisLine,
  goToEnd,
  goToStart,
  isContinuation,
  mainlineFens,
  nextPlyAt,
  playMove,
  positionAt,
  selectCursor,
  stepCursor,
  type AnalysisLine,
  type AnalysisRow,
} from '../analysisLine'

// 흑 1...Ke8?? 직후(백 차례, 2수째): Nc7+ Ke7 Nxa8 (포크)
const FORK_FEN = 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2'
const FORK_SOLUTION = ['d5c7', 'e8e7', 'c7a8']
/** 상대 실수의 ply — 흑의 1수째 */
const MISTAKE_PLY = 1

function play(line: AnalysisLine, uci: string): AnalysisLine {
  const next = playMove(line, uci.slice(0, 2), uci.slice(2, 4), uci[4])
  if (!next) throw new Error(`둘 수 없는 수: ${uci}`)
  return next
}

/** 기보 줄을 읽기 쉬운 글자로 — "2. Nc7+ Ke7", "[Kd8 Nxa8]" */
function describeRows(rows: AnalysisRow[]): string[] {
  return rows.map((r) =>
    r.type === 'moves'
      ? `${r.moveNumber}. ${r.white?.san ?? '…'} ${r.black?.san ?? '…'}`
      : `[${r.cells.map((c) => c.san).join(' ')}]`,
  )
}

describe('createAnalysisLine', () => {
  it('정답 수순을 메인라인으로 두고, 커서는 정답 마지막 수에 있다', () => {
    const line = createAnalysisLine(FORK_FEN, FORK_SOLUTION)

    expect(line.mainline.map((p) => p.san)).toEqual(['Nc7+', 'Ke7', 'Nxa8'])
    expect(line.variation).toBeNull()
    expect(line.cursor).toEqual({ line: 'main', index: 2 })
    expect(positionAt(line).lastMove).toEqual({ from: 'c7', to: 'a8' })
  })

  it('둘 수 없는 수가 나오면 그 앞까지만 메인라인에 넣는다', () => {
    const line = createAnalysisLine(FORK_FEN, ['d5c7', 'e8e1', 'c7a8'])

    expect(line.mainline.map((p) => p.san)).toEqual(['Nc7+'])
    expect(line.cursor).toEqual({ line: 'main', index: 0 })
  })

  it('mainlineFens는 시작 장면 + 정답 수마다의 장면이다', () => {
    const line = createAnalysisLine(FORK_FEN, FORK_SOLUTION)

    expect(mainlineFens(line)).toEqual([FORK_FEN, ...line.mainline.map((p) => p.fen)])
  })
})

describe('playMove', () => {
  it('정답 다음 수와 같은 수를 두면 새 수순 없이 메인라인을 따라간다', () => {
    const line = play(goToStart(createAnalysisLine(FORK_FEN, FORK_SOLUTION)), 'd5c7')

    expect(line.variation).toBeNull()
    expect(line.cursor).toEqual({ line: 'main', index: 0 })
  })

  it('정답 끝에서 두면 정답 뒤에 이어 둔 수순이 된다', () => {
    const line = play(createAnalysisLine(FORK_FEN, FORK_SOLUTION), 'e7d6')

    expect(line.variation).toMatchObject({ start: 2, plies: [{ san: 'Kd6' }] })
    expect(isContinuation(line)).toBe(true)
    expect(line.cursor).toEqual({ line: 'variation', index: 0 })
  })

  it('정답 중간에서 다른 수를 두면 그 자리에서 갈라진 수순이 된다', () => {
    const base = selectCursor(createAnalysisLine(FORK_FEN, FORK_SOLUTION), { line: 'main', index: 0 })
    const line = play(play(base, 'e8d8'), 'c7a8')

    expect(line.variation).toMatchObject({ start: 0, plies: [{ san: 'Kd8' }, { san: 'Nxa8' }] })
    expect(isContinuation(line)).toBe(false)
    expect(line.cursor).toEqual({ line: 'variation', index: 1 })
    expect(line.mainline).toHaveLength(3)
  })

  it('수순 중간으로 돌아가 다른 수를 두면 그 뒤를 잘라 내고 새 수로 잇는다', () => {
    const base = selectCursor(createAnalysisLine(FORK_FEN, FORK_SOLUTION), { line: 'main', index: 0 })
    const branched = play(play(base, 'e8d8'), 'c7a8')
    const line = play(selectCursor(branched, { line: 'variation', index: 0 }), 'g1g2')

    expect(line.variation?.plies.map((p) => p.san)).toEqual(['Kd8', 'Kg2'])
    expect(line.cursor).toEqual({ line: 'variation', index: 1 })
  })

  it('수순의 다음 수와 같은 수를 두면 그 수로 넘어가기만 한다', () => {
    const base = selectCursor(createAnalysisLine(FORK_FEN, FORK_SOLUTION), { line: 'main', index: 0 })
    const branched = play(play(base, 'e8d8'), 'c7a8')
    const line = play(selectCursor(branched, { line: 'variation', index: 0 }), 'c7a8')

    expect(line.variation).toBe(branched.variation)
    expect(line.cursor).toEqual({ line: 'variation', index: 1 })
  })

  it('갈라진 자리에서 수순 첫 수를 다시 두면 그 수순으로 들어간다', () => {
    const base = selectCursor(createAnalysisLine(FORK_FEN, FORK_SOLUTION), { line: 'main', index: 0 })
    const branched = play(base, 'e8d8')
    const line = play(selectCursor(branched, { line: 'main', index: 0 }), 'e8d8')

    expect(line.variation).toBe(branched.variation)
    expect(line.cursor).toEqual({ line: 'variation', index: 0 })
  })

  it('다른 곳에서 또 두면 이전 수순은 버리고 새 수순 하나만 남는다', () => {
    const continued = play(createAnalysisLine(FORK_FEN, FORK_SOLUTION), 'e7d6')
    const line = play(goToStart(continued), 'd5f6')

    expect(line.variation).toMatchObject({ start: -1, plies: [{ san: 'Nf6+' }] })
  })

  it('둘 수 없는 수면 null', () => {
    const line = createAnalysisLine(FORK_FEN, FORK_SOLUTION)

    expect(playMove(line, 'e7', 'e1')).toBeNull()
    expect(playMove(line, 'a8', 'a1')).toBeNull() // 상대 기물
  })
})

describe('커서 이동', () => {
  it('정답 끝에서 앞으로 가면 이어 둔 수순으로 들어가고, 그 첫 수에서 뒤로 가면 정답 끝으로 돌아온다', () => {
    const continued = play(createAnalysisLine(FORK_FEN, FORK_SOLUTION), 'e7d6')
    const atEnd = selectCursor(continued, { line: 'main', index: 2 })

    expect(stepCursor(atEnd, 1).cursor).toEqual({ line: 'variation', index: 0 })
    expect(stepCursor(continued, -1).cursor).toEqual({ line: 'main', index: 2 })
  })

  it('갈라진 수순의 첫 수에서 뒤로 가면 갈라진 장면으로 돌아간다', () => {
    const base = selectCursor(createAnalysisLine(FORK_FEN, FORK_SOLUTION), { line: 'main', index: 0 })
    const line = play(base, 'e8d8')

    expect(stepCursor(line, -1).cursor).toEqual({ line: 'main', index: 0 })
  })

  it('갈 곳이 없으면 같은 수순을 그대로 돌려준다', () => {
    const line = createAnalysisLine(FORK_FEN, FORK_SOLUTION)

    expect(stepCursor(line, 1)).toBe(line)
    expect(stepCursor(goToStart(line), -1).cursor).toEqual({ line: 'main', index: -1 })
  })

  it('goToEnd — 메인라인에서는 정답 끝, 갈라진 수순은 따라가지 않는다', () => {
    const base = selectCursor(createAnalysisLine(FORK_FEN, FORK_SOLUTION), { line: 'main', index: 0 })
    const branched = play(play(base, 'e8d8'), 'c7a8')

    expect(goToEnd(goToStart(branched)).cursor).toEqual({ line: 'main', index: 2 })
    expect(goToEnd(selectCursor(branched, { line: 'variation', index: 0 })).cursor).toEqual({ line: 'variation', index: 1 })
  })

  it('goToEnd — 정답 뒤에 이어 둔 수가 있으면 그 끝까지 간다', () => {
    const continued = play(createAnalysisLine(FORK_FEN, FORK_SOLUTION), 'e7d6')

    expect(goToEnd(goToStart(continued)).cursor).toEqual({ line: 'variation', index: 0 })
  })

  it('positionAt — 시작 장면은 직전 수가 없다', () => {
    const line = goToStart(createAnalysisLine(FORK_FEN, FORK_SOLUTION))

    expect(positionAt(line)).toEqual({ fen: FORK_FEN, lastMove: null })
  })
})

describe('nextPlyAt', () => {
  it('지금 장면에서 다음에 둘 수의 ply를 준다', () => {
    const line = createAnalysisLine(FORK_FEN, FORK_SOLUTION)
    const branched = play(selectCursor(line, { line: 'main', index: 0 }), 'e8d8')

    expect(nextPlyAt(goToStart(line), MISTAKE_PLY)).toBe(2) // 2. Nc7+
    expect(nextPlyAt(line, MISTAKE_PLY)).toBe(5) // 정답 끝 → 3... 흑
    expect(nextPlyAt(branched, MISTAKE_PLY)).toBe(4) // 2... Kd8 뒤 → 3. 백
  })
})

describe('buildAnalysisRows', () => {
  it('상대 실수부터 정답까지 백·흑 2칸 줄로 묶는다', () => {
    const line = createAnalysisLine(FORK_FEN, FORK_SOLUTION)
    const rows = buildAnalysisRows(line, 'Ke8', MISTAKE_PLY)

    expect(describeRows(rows)).toEqual(['1. … Ke8', '2. Nc7+ Ke7', '3. Nxa8 …'])
    const mistake = rows[0].type === 'moves' ? rows[0].black : null
    expect(mistake).toMatchObject({ kind: 'mistake', fen: FORK_FEN, cursor: { line: 'main', index: -1 } })
  })

  it('정답 뒤에 이어 둔 수는 같은 줄에 이어 붙는다', () => {
    const line = play(play(createAnalysisLine(FORK_FEN, FORK_SOLUTION), 'e7d6'), 'a8b6')
    const rows = buildAnalysisRows(line, 'Ke8', MISTAKE_PLY)

    expect(describeRows(rows)).toEqual(['1. … Ke8', '2. Nc7+ Ke7', '3. Nxa8 Kd6', '4. Nb6 …'])
    const continued = rows[2].type === 'moves' ? rows[2].black : null
    expect(continued).toMatchObject({ kind: 'mine', ply: 5, cursor: { line: 'variation', index: 0 } })
  })

  it('정답 중간에서 갈라진 수순은 갈라진 수가 있는 줄 바로 아래 한 줄로 둔다', () => {
    const base = selectCursor(createAnalysisLine(FORK_FEN, FORK_SOLUTION), { line: 'main', index: 0 })
    const line = play(play(base, 'e8d8'), 'c7a8')
    const rows = buildAnalysisRows(line, 'Ke8', MISTAKE_PLY)

    expect(describeRows(rows)).toEqual(['1. … Ke8', '2. Nc7+ Ke7', '[Kd8 Nxa8]', '3. Nxa8 …'])
    const variation = rows[2].type === 'variation' ? rows[2].cells : []
    expect(variation.map((c) => c.ply)).toEqual([3, 4])
  })

  it('시작 장면에서 갈라지면 상대 실수 줄 아래에 둔다', () => {
    const line = play(goToStart(createAnalysisLine(FORK_FEN, FORK_SOLUTION)), 'd5f6')
    const rows = buildAnalysisRows(line, 'Ke8', MISTAKE_PLY)

    expect(describeRows(rows)).toEqual(['1. … Ke8', '[Nf6+]', '2. Nc7+ Ke7', '3. Nxa8 …'])
  })
})
