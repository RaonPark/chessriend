import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createEngineSearch, parseUciInfo } from '../engineSearch'

const WHITE = 'white-pieces w - - 0 1'
const BLACK = 'black-pieces b - - 0 1'
const OTHER = 'other-pieces w - - 0 1'

const info = (depth: number, cp: number, move = 'e2e4') => `info depth ${depth} seldepth 9 multipv 1 score cp ${cp} nodes 1 pv ${move} e7e5`

describe('parseUciInfo', () => {
  it('둘 차례인 쪽 점수를 백 관점으로 바꾸고 pv의 첫 수를 최선수로 읽는다', () => {
    expect(parseUciInfo(info(20, 35), WHITE)).toEqual({ cp: 35, mate: null, mateWinner: null, depth: 20, bestMove: 'e2e4' })
    expect(parseUciInfo(info(20, 35, 'e7e8q'), BLACK)).toMatchObject({ cp: -35, bestMove: 'e7e8q' })
    expect(parseUciInfo('info depth 9 score mate 3 pv d1h5', BLACK)).toMatchObject({ cp: null, mate: -3, mateWinner: null })
  })

  it('이미 메이트된 장면은 차례로 승자를 적는다', () => {
    expect(parseUciInfo('info depth 0 score mate 0', BLACK)).toEqual({ cp: null, mate: 0, mateWinner: 'white', depth: 0, bestMove: null })
    expect(parseUciInfo('info depth 0 score mate 0', WHITE)).toMatchObject({ mate: 0, mateWinner: 'black' })
  })

  it('점수가 없는 줄과 경계값 줄은 평가로 읽지 않는다', () => {
    expect(parseUciInfo('info depth 20 currmove e2e4 currmovenumber 1', WHITE)).toBeNull()
    expect(parseUciInfo('info depth 24 score cp 80 lowerbound nodes 1 pv e2e4', WHITE)).toBeNull()
    expect(parseUciInfo('info depth 24 score cp -10 upperbound nodes 1 pv e2e4', WHITE)).toBeNull()
    expect(parseUciInfo('readyok', WHITE)).toBeNull()
  })
})

describe('createEngineSearch', () => {
  const send = vi.fn()
  const onUpdate = vi.fn()
  const onFinish = vi.fn()
  const onSearchingChange = vi.fn()
  const sent = () => send.mock.calls.map(([command]) => command as string)
  const create = (maxTimeMs?: number) => createEngineSearch({ send, maxDepth: 30, maxTimeMs, onUpdate, onFinish, onSearchingChange })

  function start(fen: string) {
    const search = create()
    search.setActive(true)
    search.evaluate(fen)
    send.mockClear()
    return search
  }

  beforeEach(() => vi.clearAllMocks())

  it('깊이와 시간 상한을 함께 보내고, 시간이 없으면 깊이만 보낸다', () => {
    const timed = create(30_000)
    timed.setActive(true)
    timed.evaluate(WHITE)
    expect(sent()).toEqual([`position fen ${WHITE}`, 'go depth 30 movetime 30000'])

    send.mockClear()
    const untimed = create()
    untimed.setActive(true)
    untimed.evaluate(WHITE)
    expect(sent()).toEqual([`position fen ${WHITE}`, 'go depth 30'])
  })

  it('깊어질 때마다 알리고, 상한에 닿으면 마지막 값으로 끝낸다', () => {
    const search = start(WHITE)
    search.receive(info(10, 20))
    search.receive(info(11, 40))
    search.receive('bestmove e2e4 ponder e7e5')

    expect(onUpdate.mock.calls.map(([, result]) => result.depth)).toEqual([10, 11])
    expect(onFinish).toHaveBeenCalledExactlyOnceWith(WHITE, expect.objectContaining({ depth: 11, cp: 40 }))
    expect(onSearchingChange).toHaveBeenLastCalledWith(false)
  })

  it('장면이 바뀌면 이전 탐색의 bestmove를 받은 뒤에 새로 시작하고, 그 사이에 온 값은 버린다', () => {
    const search = start(WHITE)
    search.receive(info(20, 300))
    onUpdate.mockClear()

    search.evaluate(BLACK)
    expect(sent()).toEqual(['stop'])

    // 멈춘 탐색이 뒤늦게 보내는 마지막 점수
    search.receive(info(21, 310))
    expect(onUpdate).not.toHaveBeenCalled()

    search.receive('bestmove e2e4')
    expect(sent()).toEqual(['stop', `position fen ${BLACK}`, 'go depth 30'])
    expect(onFinish).not.toHaveBeenCalled()
    expect(onSearchingChange).not.toHaveBeenCalledWith(false)

    search.receive(info(1, 15, 'e7e5'))
    expect(onUpdate).toHaveBeenCalledExactlyOnceWith(BLACK, expect.objectContaining({ depth: 1, cp: -15 }))
  })

  it('멈추는 동안 장면이 여러 번 바뀌면 마지막 장면만 탐색한다', () => {
    const search = start(WHITE)
    search.evaluate(BLACK)
    search.evaluate(OTHER)
    search.receive('bestmove e2e4')

    expect(sent()).toEqual(['stop', `position fen ${OTHER}`, 'go depth 30'])
  })

  it('탐색 중이거나 막 끝낸 장면을 다시 맡기면 그대로 둔다', () => {
    const search = start(WHITE)
    search.evaluate(WHITE)
    search.receive(info(30, 20))
    search.receive('bestmove e2e4')
    search.evaluate(WHITE)

    expect(sent()).toEqual([])
  })

  it('다른 장면을 다녀오면 끝낸 장면도 다시 탐색한다', () => {
    const search = start(WHITE)
    search.receive(info(30, 20))
    search.receive('bestmove e2e4')
    search.evaluate(BLACK)
    search.evaluate(WHITE)
    search.receive('bestmove e7e5')

    expect(sent()).toEqual([`position fen ${BLACK}`, 'go depth 30', 'stop', `position fen ${WHITE}`, 'go depth 30'])
  })

  it('엔진을 쓸 수 있기 전에 맡긴 장면은 쓸 수 있게 되면 시작한다', () => {
    const search = create()
    search.evaluate(WHITE)
    search.evaluate(BLACK)
    expect(sent()).toEqual([])

    search.setActive(true)
    expect(sent()).toEqual([`position fen ${BLACK}`, 'go depth 30'])
  })

  it('끄면 멈추고, 다시 켜면 같은 장면을 이어서 보며 앞서 본 깊이보다 얕은 값은 알리지 않는다', () => {
    const search = start(WHITE)
    search.receive(info(22, 50))
    onUpdate.mockClear()

    search.setActive(false)
    search.receive('bestmove e2e4')
    expect(sent()).toEqual(['stop'])
    expect(onSearchingChange).toHaveBeenLastCalledWith(false)

    search.setActive(true)
    expect(sent()).toEqual(['stop', `position fen ${WHITE}`, 'go depth 30'])
    search.receive(info(5, -80))
    expect(onUpdate).not.toHaveBeenCalled()
    search.receive(info(23, 55))
    expect(onUpdate).toHaveBeenCalledExactlyOnceWith(WHITE, expect.objectContaining({ depth: 23 }))
  })

  it('멈춘 탐색이 끝나기 전에 다시 켜면 bestmove를 받은 뒤 이어서 본다', () => {
    const search = start(WHITE)
    search.setActive(false)
    search.setActive(true)
    expect(sent()).toEqual(['stop'])

    search.receive('bestmove e2e4')
    expect(sent()).toEqual(['stop', `position fen ${WHITE}`, 'go depth 30'])
  })

  it('끝난 장면은 껐다 켜도 다시 탐색하지 않는다', () => {
    const search = start(WHITE)
    search.receive(info(30, 20))
    search.receive('bestmove e2e4')
    search.setActive(false)
    search.evaluate(BLACK)
    search.evaluate(WHITE)
    search.setActive(true)

    expect(sent()).toEqual([])
  })
})
