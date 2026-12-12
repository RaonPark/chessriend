import { describe, it, expect } from 'vitest'
import { renderHook, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createElement, type ReactNode } from 'react'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/mocks/server'
import { secondsLeft, useImportStatus } from '../useImportStatus'

function createWrapper() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return function Wrapper({ children }: { children: ReactNode }) {
    return createElement(QueryClientProvider, { client: queryClient }, children)
  }
}

describe('secondsLeft', () => {
  it('끝나는 시각까지 남은 초를 올려 센다', () => {
    expect(secondsLeft(10_000, 0, 60)).toBe(10)
    expect(secondsLeft(10_000, 9_800, 60)).toBe(1)
  })

  it('서버가 알려 준 초를 넘지 않는다', () => {
    expect(secondsLeft(100_000, 0, 60)).toBe(60)
  })

  it('끝났거나 쿨다운이 없으면 0', () => {
    expect(secondsLeft(10_000, 10_000, 60)).toBe(0)
    expect(secondsLeft(10_000, 12_000, 60)).toBe(0)
    expect(secondsLeft(10_000, 0, 0)).toBe(0)
  })
})

describe('useImportStatus', () => {
  it('닉네임 입력이 멈추면 마지막 게임 시각과 남은 쿨다운을 받는다', async () => {
    let requested = ''
    server.use(
      http.get('/api/games/import/status', ({ request }) => {
        requested = new URL(request.url).search
        return HttpResponse.json({ latestGameAt: '2026-12-10T12:30:00Z', cooldownRemainingSeconds: 42 })
      }),
    )

    const { result } = renderHook(() => useImportStatus('LICHESS', '  testuser '), { wrapper: createWrapper() })

    await waitFor(() => expect(result.current.latestGameAt).toBe('2026-12-10T12:30:00Z'))
    expect(result.current.cooldownSeconds).toBe(42)
    expect(requested).toBe('?source=LICHESS&username=testuser')
  })

  it('닉네임이 비어 있으면 조회하지 않고 상태가 없다', async () => {
    let called = false
    server.use(
      http.get('/api/games/import/status', () => {
        called = true
        return HttpResponse.json({ latestGameAt: null, cooldownRemainingSeconds: 0 })
      }),
    )

    const { result } = renderHook(() => useImportStatus('LICHESS', '   '), { wrapper: createWrapper() })

    await new Promise((r) => setTimeout(r, 500))
    expect(called).toBe(false)
    expect(result.current).toEqual({ latestGameAt: null, cooldownSeconds: 0 })
  })

  it('조회에 실패하면 상태가 없는 것으로 본다 (가져오기를 막지 않는다)', async () => {
    let called = false
    server.use(
      http.get('/api/games/import/status', () => {
        called = true
        return HttpResponse.json({ status: 500, error: 'Internal Server Error', message: 'boom' }, { status: 500 })
      }),
    )

    const { result } = renderHook(() => useImportStatus('LICHESS', 'testuser'), { wrapper: createWrapper() })

    await waitFor(() => expect(called).toBe(true))
    expect(result.current).toEqual({ latestGameAt: null, cooldownSeconds: 0 })
  })
})
