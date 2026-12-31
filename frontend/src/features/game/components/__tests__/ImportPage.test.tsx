import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { createGameResponse } from '@/test/mocks/fixtures'
import { ImportPage } from '../ImportPage'

/** 가져오기는 SSE(EventSource)다. 테스트에서 메시지·완료·오류를 직접 흘린다 */
class FakeEventSource {
  static last: FakeEventSource | null = null
  onmessage: ((event: MessageEvent) => void) | null = null
  onerror: (() => void) | null = null
  private listeners: Record<string, () => void> = {}
  url: string
  constructor(url: string) {
    this.url = url
    FakeEventSource.last = this
  }
  addEventListener(type: string, listener: () => void) {
    this.listeners[type] = listener
  }
  close() {}
  send(data: unknown) {
    this.onmessage?.(new MessageEvent('message', { data: JSON.stringify(data) }))
  }
  complete() {
    this.listeners.complete?.()
  }
}

async function startImport(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'testuser')
  await user.click(screen.getByText('가져오기 시작'))
  const es = FakeEventSource.last
  if (!es) throw new Error('EventSource가 열리지 않았습니다')
  return es
}

describe('ImportPage', () => {
  it('플랫폼 선택 카드를 렌더링한다', () => {
    renderWithProviders(<ImportPage />)

    expect(screen.getByText('Lichess')).toBeInTheDocument()
    expect(screen.getByText('Chess.com')).toBeInTheDocument()
  })

  it('닉네임 입력 필드를 렌더링한다', () => {
    renderWithProviders(<ImportPage />)

    expect(screen.getByPlaceholderText('lichess.org 닉네임')).toBeInTheDocument()
  })

  it('닉네임이 비어있으면 가져오기 버튼이 비활성화된다', () => {
    renderWithProviders(<ImportPage />)

    expect(screen.getByText('가져오기 시작')).toBeDisabled()
  })

  it('닉네임을 입력하면 가져오기 버튼이 활성화된다', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ImportPage />)

    await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'testuser')

    expect(screen.getByText('가져오기 시작')).not.toBeDisabled()
  })

  it('Chess.com 선택 시 placeholder가 변경된다', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ImportPage />)

    await user.click(screen.getByText('Chess.com'))

    expect(screen.getByPlaceholderText('chess.com 닉네임')).toBeInTheDocument()
  })

  it('경기 수 선택 버튼을 렌더링한다', () => {
    renderWithProviders(<ImportPage />)

    expect(screen.getByText('최근 10경기')).toBeInTheDocument()
    expect(screen.getByText('최근 50경기')).toBeInTheDocument()
    expect(screen.getByText('최근 100경기')).toBeInTheDocument()
    expect(screen.getByText('최근 200경기')).toBeInTheDocument()
  })

  it('기간 지정 토글을 클릭하면 날짜 필터를 표시한다', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ImportPage />)

    await user.click(screen.getByRole('button', { name: /기간 지정/ }))

    expect(screen.getByText('시작')).toBeInTheDocument()
    expect(screen.getByText('종료')).toBeInTheDocument()
  })

  it('게임 목록 링크를 표시한다', () => {
    renderWithProviders(<ImportPage />)
    expect(screen.getByText(/게임 목록/)).toBeInTheDocument()
  })

  it('PGN 탭을 클릭하면 PGN 입력 폼을 표시한다', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ImportPage />)

    await user.click(screen.getByText('PGN으로 가져오기'))

    expect(screen.getByLabelText('PGN 기보')).toBeInTheDocument()
    // 온라인 폼은 더 이상 보이지 않는다
    expect(screen.queryByPlaceholderText('lichess.org 닉네임')).not.toBeInTheDocument()
  })

  describe('가져오기 상태', () => {
    it('쿨다운 중이면 가져오기 버튼을 끄고 남은 초를 보여 준다', async () => {
      server.use(
        http.get('/api/games/import/status', () =>
          HttpResponse.json({ latestGameAt: null, cooldownRemainingSeconds: 42 }),
        ),
      )
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)

      await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'testuser')

      expect(await screen.findByRole('status')).toHaveTextContent('42초 뒤에 다시 가져올 수 있습니다.')
      expect(screen.getByText('가져오기 시작')).toBeDisabled()
    })

    it('이미 가져온 게임이 있어도 최신 경기부터 가져온다고 알린다', async () => {
      const seen = vi.fn()
      server.use(
        http.get('/api/games/import/status', () => {
          seen()
          return HttpResponse.json({ latestGameAt: '2026-12-10T12:30:00Z', cooldownRemainingSeconds: 0 })
        }),
      )
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)

      await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'testuser')
      await waitFor(() => expect(seen).toHaveBeenCalled())
      await act(() => new Promise((resolve) => setTimeout(resolve, 50)))

      expect(screen.getByText('최신 경기부터 가져옵니다. 이미 가져온 경기는 자동으로 건너뜁니다.')).toBeInTheDocument()
      expect(screen.queryByText(/이후 게임만 가져옵니다/)).not.toBeInTheDocument()
    })

    it('처음 가져오는 닉네임이면 쿨다운이 없다', async () => {
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)

      await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'newbie')
      await new Promise((r) => setTimeout(r, 500))

      expect(screen.getByText('최신 경기부터 가져옵니다. 이미 가져온 경기는 자동으로 건너뜁니다.')).toBeInTheDocument()
      expect(screen.queryByText(/초 뒤에 다시 가져올 수 있습니다/)).not.toBeInTheDocument()
      expect(screen.getByText('가져오기 시작')).not.toBeDisabled()
    })
  })

  describe('가져온 게임 칸', () => {
    beforeEach(() => {
      FakeEventSource.last = null
      vi.stubGlobal('EventSource', FakeEventSource)
    })
    afterEach(() => {
      vi.unstubAllGlobals()
    })

    it('처음에는 게임이 여기에 나온다는 안내를 보여 준다', () => {
      renderWithProviders(<ImportPage />)
      const results = screen.getByRole('region', { name: '가져온 게임' })
      expect(within(results).getByText('가져온 게임이 여기에 하나씩 나옵니다.')).toBeInTheDocument()
    })

    it('가져오는 동안 받은 게임을 쌓고, 끝나면 개수와 내 게임에서 보기를 보여 준다', async () => {
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)
      const es = await startImport(user)

      act(() => es.send(createGameResponse({ white: { name: 'testuser', rating: 1500 }, black: { name: 'pawnstorm', rating: 1502 } })))
      const results = screen.getByRole('region', { name: '가져온 게임' })
      expect(within(results).getByText('가져오는 중...')).toBeInTheDocument()
      expect(within(results).getByText('1개 완료')).toBeInTheDocument()
      expect(within(results).getByText('pawnstorm')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: '중단' })).toBeInTheDocument()

      act(() => es.complete())
      expect(within(results).getByText(/개 게임을 가져왔습니다\./)).toHaveTextContent('총 1개 게임을 가져왔습니다.')
      expect(within(results).getByRole('link', { name: '내 게임에서 보기' })).toHaveAttribute('href', '/games')
    })

    it('중단 버튼이 그 자리에서 가져오기 시작 버튼으로 바뀌지 않는다 (같은 요소면 브라우저가 폼을 보내 다시 시작한다)', async () => {
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)
      await startImport(user)

      const stop = screen.getByRole('button', { name: '중단' })
      await user.click(stop)

      // jsdom은 누르는 도중의 화면 갱신을 재현하지 못해, 원인인 요소 재사용을 직접 본다
      expect(screen.getByRole('button', { name: '가져오기 시작' })).not.toBe(stop)
    })

    it('게임 없이 끝나면 오류가 아니라 새 게임이 없다는 안내를 보여 준다', async () => {
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)
      const es = await startImport(user)

      act(() => es.complete())

      expect(screen.getByText('새로 가져올 게임이 없습니다.')).toBeInTheDocument()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('게임 없이 오류로 끝나면 닉네임을 확인하라고 알린다', async () => {
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)
      const es = await startImport(user)

      act(() => es.onerror?.())

      const alert = screen.getByRole('alert')
      expect(alert).toHaveTextContent('가져오는 중 오류가 발생했습니다.')
      expect(alert).toHaveTextContent('닉네임이 맞는지 확인한 뒤 다시 시도해 주세요.')
    })

    describe('사이에 빠진 게임이 있을 수 있을 때', () => {
      const GAP_MESSAGE =
        '마지막 가져온 게임과 최근 가져온 게임 사이에 게임이 더 있을 수도 있습니다. 그 기간 사이의 게임을 가져오길 바란다면 기간을 지정해서 게임을 가져와 주세요.'

      /** 최근 10경기로 가져온다. 마지막으로 가져온 게임은 12월 10일. 받을 게임은 최신부터 하루 간격 */
      async function importTen({ lastGameAt = '2026-12-10T12:00:00Z' as string | null, received = 10, period = false } = {}) {
        const answered = vi.fn()
        server.use(
          http.get('/api/games/import/status', () => {
            answered()
            return HttpResponse.json({ latestGameAt: lastGameAt, cooldownRemainingSeconds: 0 })
          }),
        )
        const user = userEvent.setup()
        renderWithProviders(<ImportPage />)
        await user.click(screen.getByText('최근 10경기'))
        if (period) {
          await user.click(screen.getByRole('button', { name: /기간 지정/ }))
          await user.click(screen.getAllByRole('button', { name: '년도' })[0])
          await user.click(screen.getByRole('button', { name: '2020년' }))
        }
        await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'testuser')
        await waitFor(() => expect(answered).toHaveBeenCalled())
        await act(() => new Promise((resolve) => setTimeout(resolve, 50)))
        await user.click(screen.getByText('가져오기 시작'))
        await waitFor(() => expect(FakeEventSource.last).not.toBeNull())
        const es = FakeEventSource.last!
        act(() => {
          for (let i = 0; i < received; i++) {
            es.send(createGameResponse({ id: `gap-${i}`, playedAt: new Date(Date.UTC(2026, 11, 30 - i, 12)).toISOString() }))
          }
        })
        return { es, user }
      }

      it('고른 경기 수만큼 모두 새 게임이고 마지막 게임까지 닿지 않았으면 끝난 뒤 알린다', async () => {
        const { es } = await importTen() // 12월 21일까지 받음
        expect(screen.queryByText(GAP_MESSAGE)).not.toBeInTheDocument()

        act(() => es.complete())

        expect(screen.getByText(GAP_MESSAGE)).toBeInTheDocument()
      })

      it.each([
        ['고른 경기 수보다 적게 들어왔으면', { received: 9 }],
        ['처음 가져오는 닉네임이면', { lastGameAt: null }],
        ['마지막 게임보다 오래된 게임까지 받았으면', { lastGameAt: '2026-12-25T12:00:00Z' }],
        ['기간을 골랐으면', { period: true }],
      ])('%s 알리지 않는다', async (_, options) => {
        const { es } = await importTen(options)

        act(() => es.complete())

        expect(screen.getByText(/개 게임을 가져왔습니다\./)).toBeInTheDocument()
        expect(screen.queryByText(GAP_MESSAGE)).not.toBeInTheDocument()
      })

      it('도중에 중단했으면 알리지 않는다', async () => {
        const { user } = await importTen()

        await user.click(screen.getByRole('button', { name: '중단' }))

        expect(screen.queryByText(GAP_MESSAGE)).not.toBeInTheDocument()
      })
    })

    it('PGN으로 만든 게임은 오른쪽 칸에 쌓인다', async () => {
      server.use(
        http.post('/api/games/from-pgn', () =>
          HttpResponse.json(createGameResponse({ source: 'PGN', white: { name: 'Morphy', rating: null }, black: { name: 'Duke', rating: null } })),
        ),
      )
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)

      await user.click(screen.getByText('PGN으로 가져오기'))
      await user.type(screen.getByLabelText('PGN 기보'), '1. e4 e5 1-0')
      await user.click(screen.getByRole('button', { name: '게임 가져오기' }))

      const results = screen.getByRole('region', { name: '가져온 게임' })
      expect(await within(results).findByText('Morphy')).toBeInTheDocument()
      expect(within(results).getByText(/개 게임을 가져왔습니다\./)).toHaveTextContent('1개 게임을 가져왔습니다.')
    })
  })
})
