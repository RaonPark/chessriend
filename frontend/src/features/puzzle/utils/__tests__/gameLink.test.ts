import { describe, expect, it } from 'vitest'
import { createMistakePuzzle, createPuzzle } from '@/test/mocks/fixtures'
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

  it('내 실수 퍼즐이면 내 실수 직전 장면 + 최선수부터 엔진 수순(line)을 넘긴다', () => {
    const puzzle = createMistakePuzzle()

    expect(puzzleGamePath(puzzle)).toBe('/games/351049825678000200?move=54&line=e6f5,f1e2,f5e4,e5c7,b4e7')
  })

  it('내 실수 퍼즐의 엔진 수순이 비어 있으면 line을 붙이지 않는다', () => {
    const puzzle = createMistakePuzzle({ bestLine: [] })

    expect(puzzleGamePath(puzzle)).toBe('/games/351049825678000200?move=54')
  })
})
