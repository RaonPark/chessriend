import type { ReactNode } from 'react'
import { QueryClientProvider } from '@tanstack/react-query'
import { renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { server } from '@/test/mocks/server'
import { createTestQueryClient } from '@/test/test-utils'
import { usePatchNoteStore } from '../../stores/patchNoteStore'
import { useUnreadPatchNote } from '../useUnreadPatchNote'

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={createTestQueryClient()}>{children}</QueryClientProvider>
}

describe('useUnreadPatchNote', () => {
  beforeEach(() => {
    localStorage.clear()
    usePatchNoteStore.setState({ lastSeenVersion: null })
  })

  it('처음 온 브라우저는 N 없이 최신 버전(1.2.1)을 본 것으로 기록한다', async () => {
    const { result } = renderHook(() => useUnreadPatchNote(), { wrapper })

    await waitFor(() => expect(usePatchNoteStore.getState().lastSeenVersion).toBe('1.2.1'))
    expect(result.current).toBe(false)
  })

  it('마지막으로 본 버전보다 새 버전이 있으면 true', async () => {
    usePatchNoteStore.setState({ lastSeenVersion: '1.2.0' })

    const { result } = renderHook(() => useUnreadPatchNote(), { wrapper })

    await waitFor(() => expect(result.current).toBe(true))
    // 화면을 열기 전에는 본 것으로 바꾸지 않는다
    expect(usePatchNoteStore.getState().lastSeenVersion).toBe('1.2.0')
  })

  it('최신 버전을 이미 봤으면 false', async () => {
    usePatchNoteStore.setState({ lastSeenVersion: '1.2.1' })

    const { result } = renderHook(() => useUnreadPatchNote(), { wrapper })

    await waitFor(() => expect(result.current).toBe(false))
  })

  it('패치 노트가 하나도 없으면 false, 아무것도 기록하지 않는다', async () => {
    server.use(http.get('/api/patch-notes', () => HttpResponse.json([])))

    const { result } = renderHook(() => useUnreadPatchNote(), { wrapper })

    await waitFor(() => expect(result.current).toBe(false))
    expect(usePatchNoteStore.getState().lastSeenVersion).toBeNull()
  })

  it('목록을 못 받으면 false', async () => {
    server.use(http.get('/api/patch-notes', () => HttpResponse.json({ message: 'Error' }, { status: 500 })))
    usePatchNoteStore.setState({ lastSeenVersion: '1.0.0' })

    const { result } = renderHook(() => useUnreadPatchNote(), { wrapper })

    await waitFor(() => expect(result.current).toBe(false))
  })
})
