import { describe, expect, it } from 'vitest'
import { createPuzzle } from '@/test/mocks/fixtures'
import { puzzleGamePath } from '../gameLink'

describe('puzzleGamePath', () => {
  it('실전에서 놓친 퍼즐이면 퍼즐 시작 장면 + 정답 수순(line)을 넘긴다', () => {
    const puzzle = createPuzzle({ moveIndex: 2, foundInGame: false })

    expect(puzzleGamePath(puzzle)).toBe('/games/351049825678000128?move=1&line=d5c7,e8e7,c7a8')
  })

  it('실전에서 찾은 퍼즐이면 line 없이 그 장면만', () => {
    const puzzle = createPuzzle({ moveIndex: 2, foundInGame: true })

    expect(puzzleGamePath(puzzle)).toBe('/games/351049825678000128?move=1')
  })

  it('정답 수순이 비어 있으면 line을 붙이지 않는다', () => {
    const puzzle = createPuzzle({ foundInGame: false, solution: [] })

    expect(puzzleGamePath(puzzle)).toBe('/games/351049825678000128?move=1')
  })
})
