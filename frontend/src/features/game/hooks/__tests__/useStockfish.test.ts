import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/mocks/server'
import { useStockfish } from '../useStockfish'

/** WASM 엔진 대역 — 받은 명령을 기록하고, 테스트가 listen으로 출력을 흘려보낸다 */
const wasm = vi.hoisted(() => ({
  commands: [] as string[],
  engine: null as { listen: (line: string) => void } | null,
}))
vi.mock('@lichess-org/stockfish-web/sf_18_smallnet.js', () => ({
  default: async () => {
    const engine = {
      uci: (command: string) => wasm.commands.push(command),
      listen: () => {},
      getRecommendedNnue: () => 'test.nnue',
      setNnueBuffer: () => {},
    }
    wasm.engine = engine
    return engine
  },
}))

const FEN = 'pieces w - - 0 1'
const GO = ['position fen ' + FEN, 'go depth 30 movetime 30000']
const LIVE = { maxDepth: 30, maxTimeMs: 30_000, pauseWhenHidden: true }

const searchCommands = () => wasm.commands.filter((c) => c !== 'uci' && c !== 'isready')
const emit = (line: string) => act(() => wasm.engine?.listen(line))

function setHidden(hidden: boolean) {
  vi.spyOn(document, 'hidden', 'get').mockReturnValue(hidden)
  act(() => {
    document.dispatchEvent(new Event('visibilitychange'))
  })
}

async function renderReady(options: Parameters<typeof useStockfish>[0] = LIVE) {
  const view = renderHook(() => useStockfish(options))
  act(() => view.result.current.evaluate(FEN))
  await waitFor(() => expect(view.result.current.isReady).toBe(true))
  return view
}

describe('useStockfish', () => {
  beforeEach(() => {
    wasm.commands = []
    wasm.engine = null
    server.use(http.get('/test.nnue', () => HttpResponse.arrayBuffer(new ArrayBuffer(8))))
  })

  afterEach(() => vi.restoreAllMocks())

  it('로딩 중에 맡긴 포지션을 준비되면 탐색하고, 깊어질 때마다 평가를 바꾼다', async () => {
    const { result } = await renderReady()
    expect(searchCommands()).toEqual(GO)
    expect(result.current.isEvaluating).toBe(true)

    emit('info depth 12 score cp 30 pv e2e4')
    expect(result.current.evaluation).toMatchObject({ depth: 12, cp: 30 })
    expect(result.current.evaluationFen).toBe(FEN)

    emit('info depth 13 score cp 45 pv d2d4')
    expect(result.current.evaluation).toMatchObject({ depth: 13, cp: 45, bestMove: 'd2d4' })
  })

  it('상한까지 끝나면 onResult로 최종 평가를 알린다', async () => {
    const onResult = vi.fn()
    const { result } = await renderReady({ maxDepth: 18, onResult })
    expect(searchCommands()).toEqual(['position fen ' + FEN, 'go depth 18'])

    emit('info depth 18 score cp 30 pv e2e4')
    emit('bestmove e2e4')

    expect(onResult).toHaveBeenCalledExactlyOnceWith(FEN, expect.objectContaining({ depth: 18, cp: 30 }))
    expect(result.current.isEvaluating).toBe(false)
  })

  it('탭이 가려지면 멈추고, 돌아오면 이어서 탐색한다', async () => {
    await renderReady()

    setHidden(true)
    emit('bestmove e2e4')
    expect(searchCommands()).toEqual([...GO, 'stop'])

    setHidden(false)
    expect(searchCommands()).toEqual([...GO, 'stop', ...GO])
  })

  it('pauseWhenHidden이 없으면 탭이 가려져도 계속한다', async () => {
    await renderReady({ maxDepth: 18 })
    setHidden(true)

    expect(searchCommands()).not.toContain('stop')
  })

  it('화면을 떠나면 멈추고 엔진을 끝낸다', async () => {
    const { unmount } = await renderReady()
    unmount()

    expect(searchCommands()).toEqual([...GO, 'stop', 'quit'])
  })

  it('엔진을 받는 사이에 화면을 떠나면 탐색을 시작하지 않고 끝낸다', async () => {
    let respond = () => {}
    const downloading = new Promise<void>((resolve) => (respond = resolve))
    const requested = vi.fn()
    server.use(
      http.get('/test.nnue', async () => {
        requested()
        await downloading
        return HttpResponse.arrayBuffer(new ArrayBuffer(8))
      }),
    )
    const { result, unmount } = renderHook(() => useStockfish(LIVE))
    act(() => result.current.evaluate(FEN))
    await waitFor(() => expect(requested).toHaveBeenCalled())

    unmount()
    respond()

    await waitFor(() => expect(wasm.commands).toEqual(['quit']))
  })
})
