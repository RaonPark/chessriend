import { describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router-dom'
import { renderWithProviders } from '@/test/test-utils'
import { server } from '@/test/mocks/server'
import { createGameResponse } from '@/test/mocks/fixtures'
import { GameDetailPage } from '../GameDetailPage'
import { useBoardStore } from '../../stores/boardStore'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 포지션 전환에서 throw → 포지션만 노출하는 대역
vi.mock('react-chessboard', async (importOriginal) => ({
  ...(await importOriginal<typeof import('react-chessboard')>()), // 이름표의 잡은 기물 그림(defaultPieces)은 진짜를 쓴다
  Chessboard: ({ options }: { options: { position: string } }) => (
    <div data-testid="chessboard" data-position={options.position} />
  ),
}))

function renderAt(url: string) {
  return renderWithProviders(
    <Routes>
      <Route path="/games/:id" element={<GameDetailPage />} />
    </Routes>,
    { initialEntries: [url] },
  )
}

const game = createGameResponse({
  id: '77',
  moves: [
    { number: 1, color: 'WHITE', san: 'e4' },
    { number: 1, color: 'BLACK', san: 'e5' },
    { number: 2, color: 'WHITE', san: 'Nf3' },
    { number: 2, color: 'BLACK', san: 'Nc6' },
  ],
})

describe('GameDetailPage ?move=', () => {
  it('?move=N 이면 그 수를 둔 직후 포지션으로 연다 (퍼즐 → 원본 게임)', async () => {
    server.use(http.get('/api/games/77', () => HttpResponse.json(game)))

    renderAt('/games/77?move=2')

    await waitFor(() => expect(useBoardStore.getState().currentIndex).toBe(2))
    // 1.e4 e5 2.Nf3 직후 (흑 차례)
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/ b KQkq - 1 2$/)
  })

  it('?move 가 없거나 숫자가 아니면 시작 포지션', async () => {
    server.use(http.get('/api/games/77', () => HttpResponse.json(game)))

    renderAt('/games/77?move=abc')

    await waitFor(() => expect(screen.getByTestId('chessboard')).toBeInTheDocument())
    expect(useBoardStore.getState().currentIndex).toBe(-1)
  })
})

describe('GameDetailPage ?move=&line= (퍼즐 → 경기 보러 가기, 실전에서 놓친 정답)', () => {
  /** 게임 응답 + 메모 저장(PUT) 요청 본문을 남긴다 */
  function mockGame(annotations = game.annotations) {
    const saved: unknown[] = []
    server.use(
      http.get('/api/games/77', () => HttpResponse.json({ ...game, annotations })),
      http.put('/api/games/77/annotations', async ({ request }) => {
        saved.push(await request.json())
        return new HttpResponse(null, { status: 204 })
      }),
    )
    return saved
  }

  it('정답 수순을 저장 전 변형선으로 넣고 갈라진 장면을 보여 주며, 변형선 저장 버튼을 둔다', async () => {
    mockGame()

    renderAt('/games/77?move=1&line=f1c4,g8f6')

    expect(await screen.findByRole('button', { name: '변형선 저장' })).toBeInTheDocument()
    const s = useBoardStore.getState()
    expect(s.isInVariation).toBe(true)
    expect(s.activeVariationIndex).toBe(-1)
    expect(s.variationMoves).toEqual(['Bc4', 'Nf6'])
    // 1.e4 e5 직후 (백 차례) — 갈라진 장면
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/ w KQkq - 0 2$/)
  })

  it('변형선 저장 한 번으로 변형선을 서버에 저장하고, 버튼은 사라진다', async () => {
    const saved = mockGame()
    const user = userEvent.setup()
    renderAt('/games/77?move=1&line=f1c4,g8f6')

    await user.click(await screen.findByRole('button', { name: '변형선 저장' }))

    await waitFor(() => expect(saved).toHaveLength(1))
    expect(saved[0]).toMatchObject({ variations: [{ startMoveIndex: 1, moves: ['Bc4', 'Nf6'] }] })
    await waitFor(() => expect(useBoardStore.getState().annotationsDirty).toBe(false))
    expect(screen.queryByRole('button', { name: '변형선 저장' })).not.toBeInTheDocument()
  })

  it('변형선을 나가면 버튼도 사라진다 (저장 전 변형선은 버려짐)', async () => {
    mockGame()
    const user = userEvent.setup()
    renderAt('/games/77?move=1&line=f1c4,g8f6')
    await screen.findByRole('button', { name: '변형선 저장' })

    await user.keyboard('{Escape}')

    await waitFor(() => expect(useBoardStore.getState().isInVariation).toBe(false))
    expect(screen.queryByRole('button', { name: '변형선 저장' })).not.toBeInTheDocument()
  })

  it('이미 저장해 둔 변형선이면 그 변형선을 열고 저장 버튼은 두지 않는다', async () => {
    mockGame({
      moveComments: {},
      variations: [{ startMoveIndex: 1, moves: ['Bc4', 'Nf6', 'd3'], comment: '', moveComments: {} }],
    })

    renderAt('/games/77?move=1&line=f1c4,g8f6')

    await waitFor(() => expect(useBoardStore.getState().activeVariationIndex).toBe(0))
    expect(useBoardStore.getState().variationIndex).toBe(-1)
    expect(screen.queryByRole('button', { name: '변형선 저장' })).not.toBeInTheDocument()
  })

  it('move 가 없으면 line 을 무시한다', async () => {
    mockGame()

    renderAt('/games/77?line=f1c4,g8f6')
    await waitFor(() => expect(screen.getByTestId('chessboard')).toBeInTheDocument())
    expect(useBoardStore.getState().isInVariation).toBe(false)
    expect(useBoardStore.getState().currentIndex).toBe(-1)
  })

  it('line 이 UCI 모양이 아니면 그 장면만 연다', async () => {
    mockGame()

    renderAt('/games/77?move=1&line=Bc4,Nf6')

    await waitFor(() => expect(useBoardStore.getState().currentIndex).toBe(1))
    expect(useBoardStore.getState().isInVariation).toBe(false)
    expect(screen.queryByRole('button', { name: '변형선 저장' })).not.toBeInTheDocument()
  })
})
