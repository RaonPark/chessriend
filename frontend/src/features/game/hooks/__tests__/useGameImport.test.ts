import { describe, it, expect, vi, beforeEach } from 'vitest'
import { renderHook, act, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createElement, type ReactNode } from 'react'
import { useGameImport } from '../useGameImport'
import { createGameResponse } from '@/test/mocks/fixtures'
import { loggedOutHandlers } from '@/test/mocks/handlers'
import { server } from '@/test/mocks/server'
import type { ImportParams } from '../../types/game'

// EventSource mock
class MockEventSource {
  url: string
  onmessage: ((event: MessageEvent) => void) | null = null
  onerror: (() => void) | null = null
  close = vi.fn()
  private listeners = new Map<string, Array<(event: Event) => void>>()

  constructor(url: string) {
    this.url = url
    MockEventSource.instances.push(this)
  }

  addEventListener(type: string, callback: (event: Event) => void) {
    const list = this.listeners.get(type) ?? []
    list.push(callback)
    this.listeners.set(type, list)
  }

  removeEventListener(type: string, callback: (event: Event) => void) {
    const list = this.listeners.get(type)
    if (!list) return
    this.listeners.set(type, list.filter((cb) => cb !== callback))
  }

  /** 테스트에서 custom event (예: 'complete')를 트리거할 때 사용 */
  dispatch(type: string, event: Event = new Event(type)) {
    for (const cb of this.listeners.get(type) ?? []) cb(event)
  }

  static instances: MockEventSource[] = []
  static reset() {
    MockEventSource.instances = []
  }
}

vi.mock('../api/gameApi', () => ({
  createImportEventSource: vi.fn((params) => {
    return new MockEventSource(`/api/games/import?source=${params.source}&username=${params.username}`)
  }),
}))

function createWrapper() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return function Wrapper({ children }: { children: ReactNode }) {
    return createElement(QueryClientProvider, { client: queryClient }, children)
  }
}

/** 가져오기를 시작하고, 세션 확인이 끝나 EventSource가 열릴 때까지 기다린다 */
async function start(result: { current: ReturnType<typeof useGameImport> }, username = 'testuser') {
  const opened = MockEventSource.instances.length
  const params: ImportParams = { source: 'LICHESS', username }
  act(() => result.current.startImport(params))
  await waitFor(() => expect(MockEventSource.instances).toHaveLength(opened + 1))
}

describe('useGameImport', () => {
  beforeEach(() => {
    MockEventSource.reset()
    vi.stubGlobal('EventSource', MockEventSource)
  })

  it('초기 상태는 importing: false, games: [], error: null', () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    expect(result.current.isImporting).toBe(false)
    expect(result.current.importedGames).toEqual([])
    expect(result.current.error).toBeNull()
  })

  it('startImport 호출 시 isImporting이 true가 된다', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result)

    expect(result.current.isImporting).toBe(true)
    expect(MockEventSource.instances).toHaveLength(1)
  })

  it('onmessage로 게임을 누적한다', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result)

    const es = MockEventSource.instances[0]
    const game = createGameResponse()

    act(() => {
      es.onmessage?.(new MessageEvent('message', { data: JSON.stringify(game) }))
    })

    expect(result.current.importedGames).toHaveLength(1)
    expect(result.current.importedGames[0].id).toBe(game.id)
  })

  it('데이터 수신 후 onerror 시 정상 종료 (isImporting: false, error: null)', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result)

    const es = MockEventSource.instances[0]
    const game = createGameResponse()

    act(() => {
      es.onmessage?.(new MessageEvent('message', { data: JSON.stringify(game) }))
    })

    act(() => {
      es.onerror?.()
    })

    expect(result.current.isImporting).toBe(false)
    expect(result.current.error).toBeNull()
    expect(es.close).toHaveBeenCalled()
  })

  it('데이터 없이 onerror 시 에러 상태', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result)

    const es = MockEventSource.instances[0]

    act(() => {
      es.onerror?.()
    })

    expect(result.current.isImporting).toBe(false)
    expect(result.current.error).toBeTruthy()
    expect(es.close).toHaveBeenCalled()
  })

  it('게임 없이 완료되면 오류가 아니라 noNewGames로 끝난다', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result)
    const es = MockEventSource.instances[0]
    act(() => {
      es.dispatch('complete')
    })

    expect(result.current.isImporting).toBe(false)
    expect(result.current.noNewGames).toBe(true)
    expect(result.current.error).toBeNull()
  })

  it('게임을 받고 완료되면 noNewGames가 아니다, 다시 시작하면 초기화된다', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result)
    act(() => {
      MockEventSource.instances[0].dispatch('complete')
    })
    expect(result.current.noNewGames).toBe(true)

    await start(result)
    expect(result.current.noNewGames).toBe(false)
    const es = MockEventSource.instances[1]
    act(() => {
      es.onmessage?.(new MessageEvent('message', { data: JSON.stringify(createGameResponse()) }))
    })
    act(() => {
      es.dispatch('complete')
    })

    expect(result.current.importedGames).toHaveLength(1)
    expect(result.current.noNewGames).toBe(false)
  })

  it('cancelImport 호출 시 EventSource를 닫고 importing을 중단한다', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result)

    const es = MockEventSource.instances[0]

    act(() => {
      result.current.cancelImport()
    })

    expect(es.close).toHaveBeenCalled()
    expect(result.current.isImporting).toBe(false)
  })

  it('연속 startImport 호출 시 이전 EventSource를 닫는다', async () => {
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    await start(result, 'user1')
    const firstEs = MockEventSource.instances[0]

    await start(result, 'user2')

    expect(firstEs.close).toHaveBeenCalled()
    expect(MockEventSource.instances).toHaveLength(2)
  })

  it('로그인이 끝났으면 EventSource를 열지 않고 오류로 끝낸다', async () => {
    server.use(...loggedOutHandlers)
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    act(() => result.current.startImport({ source: 'LICHESS', username: 'testuser' }))
    expect(result.current.isImporting).toBe(true)

    await waitFor(() => expect(result.current.isImporting).toBe(false))
    expect(result.current.error).toBeTruthy()
    expect(MockEventSource.instances).toHaveLength(0)
  })

  it('세션을 확인하는 동안 취소하면 EventSource를 열지 않는다', async () => {
    let confirmed = false
    server.events.on('response:mocked', () => { confirmed = true })
    const { result } = renderHook(() => useGameImport(), { wrapper: createWrapper() })

    act(() => {
      result.current.startImport({ source: 'LICHESS', username: 'testuser' })
      result.current.cancelImport()
    })
    await waitFor(() => expect(confirmed).toBe(true))
    await act(() => new Promise((resolve) => setTimeout(resolve)))
    server.events.removeAllListeners()

    expect(MockEventSource.instances).toHaveLength(0)
    expect(result.current.isImporting).toBe(false)
  })

  describe('가져오기 상태 다시 받기', () => {
    async function setup() {
      const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
      const invalidate = vi.spyOn(queryClient, 'invalidateQueries')
      const wrapper = ({ children }: { children: ReactNode }) =>
        createElement(QueryClientProvider, { client: queryClient }, children)
      const { result } = renderHook(() => useGameImport(), { wrapper })
      await start(result)
      return { invalidate, es: MockEventSource.instances[0] }
    }

    const importStatusKey = { queryKey: ['games', 'importStatus'] }

    it('완료되면 상태를 다시 받는다 (서버가 쿨다운을 건다)', async () => {
      const { invalidate, es } = await setup()

      act(() => {
        es.dispatch('complete')
      })

      expect(invalidate).toHaveBeenCalledWith(importStatusKey)
    })

    it('오류로 끝나도 상태를 다시 받는다 (429 쿨다운은 EventSource가 읽지 못한다)', async () => {
      const { invalidate, es } = await setup()

      act(() => {
        es.onerror?.()
      })

      expect(invalidate).toHaveBeenCalledWith(importStatusKey)
    })
  })
})
