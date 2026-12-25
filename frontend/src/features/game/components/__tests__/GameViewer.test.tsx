import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { http, HttpResponse } from 'msw'
import { createTestQueryClient } from '@/test/test-utils'
import { server } from '@/test/mocks/server'
import { createGameResponse, createPagedResponse } from '@/test/mocks/fixtures'
import { GameDetailPage } from '../GameDetailPage'
import { ANALYSIS_STATUS_POLL_MS } from '../../api/queries'
import { gameKeys } from '../../api/queryKeys'
import type { AnalysisBlockReason, GameAnalysis } from '../../types/game'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 포지션 전환에서 throw → 포지션만 노출하는 대역
vi.mock('react-chessboard', async (importOriginal) => ({
  ...(await importOriginal<typeof import('react-chessboard')>()),
  Chessboard: () => <div data-testid="chessboard" />,
}))

// WASM 엔진은 jsdom 에서 뜨지 않는다 — 준비된 것으로 두어 「게임 분석」 버튼을 켠다
vi.mock('../../hooks/useStockfish', () => ({
  useStockfish: () => ({ isReady: true, evaluation: null, isEvaluating: false, evaluate: vi.fn() }),
}))

/** 일괄 분석 SSE 대역 — 테스트가 'complete' 이벤트를 직접 보낸다 */
class MockEventSource {
  url: string
  onerror: (() => void) | null = null
  close = vi.fn()
  private listeners = new Map<string, Array<(event: Event) => void>>()

  constructor(url: string) {
    this.url = url
    MockEventSource.instances.push(this)
  }

  addEventListener(type: string, callback: (event: Event) => void) {
    this.listeners.set(type, [...(this.listeners.get(type) ?? []), callback])
  }

  dispatch(type: string, data: unknown) {
    const event = new MessageEvent(type, { data: JSON.stringify(data) })
    for (const cb of this.listeners.get(type) ?? []) cb(event)
  }

  static instances: MockEventSource[] = []
}

const game = createGameResponse({
  id: '42',
  moves: [
    { number: 1, color: 'WHITE', san: 'e4' },
    { number: 1, color: 'BLACK', san: 'e5' },
  ],
})

const analysis: GameAnalysis = {
  depth: 18,
  analyzedAt: '2026-12-21T07:52:12Z',
  evaluations: [
    { moveIndex: 0, evalBefore: { cp: 20, mate: null }, evalAfter: { cp: 30, mate: null }, cpLoss: 0, classification: null },
    { moveIndex: 1, evalBefore: { cp: 30, mate: null }, evalAfter: { cp: 25, mate: null }, cpLoss: 0, classification: null },
  ],
}

function renderGame(queryClient = createTestQueryClient()) {
  render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/games/42']}>
        <Routes>
          <Route path="/games/:id" element={<GameDetailPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

/** 게임 분석 상태 응답을 순서대로 준다(마지막 것은 계속 되풀이) */
function respondStatus(...reasons: Array<AnalysisBlockReason | null>) {
  let i = 0
  server.use(
    http.get('/api/games/42/analysis/run/status', () => {
      const blockedBy = reasons[Math.min(i++, reasons.length - 1)]
      return HttpResponse.json({ blockedBy })
    }),
  )
}

const CONCURRENT_MESSAGE = '다른 게임을 분석하고 있습니다.'
const ERROR_MESSAGE = '분석 중 오류가 발생했습니다. 잠시 후 다시 시도해주세요.'

describe('GameViewer 게임 분석', () => {
  beforeEach(() => {
    MockEventSource.instances = []
    vi.stubGlobal('EventSource', MockEventSource)
    server.use(http.get('/api/games/42', () => HttpResponse.json(game)))
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('분석을 마치면 목록과 오프닝 머리판을 다시 받는다 (돌아갔을 때 미분석으로 보이지 않게)', async () => {
    const queryClient = createTestQueryClient()
    // 복기 화면에 오기 전에 본 목록·오프닝 머리판 — 분석 요약이 없던 때의 캐시
    const listKey = gameKeys.list({ page: 0 })
    const openingKey = gameKeys.openingSummary({ openingFamily: 'Italian Game' })
    queryClient.setQueryData(listKey, createPagedResponse([game]))
    queryClient.setQueryData(openingKey, { avgAcpl: null })

    renderGame(queryClient)

    await userEvent.click(await screen.findByRole('button', { name: '게임 분석' }))
    act(() => {
      MockEventSource.instances[0].dispatch('complete', analysis)
    })

    expect(queryClient.getQueryState(listKey)?.isInvalidated).toBe(true)
    expect(queryClient.getQueryState(openingKey)?.isInvalidated).toBe(true)
  })

  it('누른 뒤에 한도로 거절되면 오류 대신 한도 문구를 보여 준다', async () => {
    respondStatus(null, 'CONCURRENT_LIMIT')
    renderGame()

    await userEvent.click(await screen.findByRole('button', { name: '게임 분석' }))
    act(() => MockEventSource.instances[0].onerror?.())

    expect(await screen.findByText(CONCURRENT_MESSAGE)).toBeInTheDocument()
    expect(screen.queryByText(ERROR_MESSAGE)).not.toBeInTheDocument()
  })

  it('한도가 아닌 이유로 실패하면 오류 문구를 보여 주고 다시 누를 수 있다', async () => {
    renderGame()

    await userEvent.click(await screen.findByRole('button', { name: '게임 분석' }))
    act(() => MockEventSource.instances[0].onerror?.())

    expect(await screen.findByText(ERROR_MESSAGE)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '게임 분석' })).toBeEnabled()
  })

  it('다른 게임을 분석하는 동안에는 막고, 끝나면 다시 켠다', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      respondStatus('CONCURRENT_LIMIT', null)
      renderGame()
      expect(await screen.findByText(CONCURRENT_MESSAGE)).toBeInTheDocument()
      expect(screen.getByRole('button', { name: '게임 분석' })).toBeDisabled()

      await act(() => vi.advanceTimersByTimeAsync(ANALYSIS_STATUS_POLL_MS))

      await waitFor(() => expect(screen.getByRole('button', { name: '게임 분석' })).toBeEnabled())
      expect(screen.queryByText(CONCURRENT_MESSAGE)).not.toBeInTheDocument()
    } finally {
      vi.useRealTimers()
    }
  })

  it('상태를 받지 못하면 막지 않는다', async () => {
    server.use(http.get('/api/games/42/analysis/run/status', () => new HttpResponse(null, { status: 500 })))
    renderGame()

    expect(await screen.findByRole('button', { name: '게임 분석' })).toBeEnabled()
  })
})
