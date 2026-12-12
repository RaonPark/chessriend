import { describe, expect, it } from 'vitest'
import { parseLineParam, playUciLine } from '../lineParam'

describe('parseLineParam', () => {
  it('쉼표로 구분한 UCI 수순을 배열로', () => {
    expect(parseLineParam('d5c7,e8e7,c7a8')).toEqual(['d5c7', 'e8e7', 'c7a8'])
    expect(parseLineParam('e7e8q')).toEqual(['e7e8q'])
  })

  it('비었거나 UCI 모양이 아닌 값이 하나라도 있으면 undefined', () => {
    expect(parseLineParam(null)).toBeUndefined()
    expect(parseLineParam('')).toBeUndefined()
    expect(parseLineParam('d5c7,Nc7')).toBeUndefined()
    expect(parseLineParam('d5c7,,c7a8')).toBeUndefined()
    expect(parseLineParam('d5c7,e7e8k')).toBeUndefined()
    expect(parseLineParam('i1a1')).toBeUndefined()
  })
})

describe('playUciLine', () => {
  const FORK_FEN = 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2'

  it('수순을 차례로 두어 SAN과 각 수 뒤 장면을 준다', () => {
    const { sans, fens } = playUciLine(FORK_FEN, ['d5c7', 'e8e7', 'c7a8'])

    expect(sans).toEqual(['Nc7+', 'Ke7', 'Nxa8'])
    expect(fens).toHaveLength(3)
    expect(fens[2]).toMatch(/^N7\//)
  })

  it('둘 수 없는 수가 나오면 그 앞까지', () => {
    expect(playUciLine(FORK_FEN, ['d5c7', 'e8e1', 'c7a8']).sans).toEqual(['Nc7+'])
    expect(playUciLine(FORK_FEN, ['a1a2']).sans).toEqual([])
  })
})
