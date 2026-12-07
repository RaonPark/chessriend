import { describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router-dom'
import { renderWithProviders } from '@/test/test-utils'
import { server } from '@/test/mocks/server'
import { createGameResponse } from '@/test/mocks/fixtures'
import { GameDetailPage } from '../GameDetailPage'
import { useBoardStore } from '../../stores/boardStore'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 포지션 전환에서 throw → 포지션만 노출하는 대역
vi.mock('react-chessboard', () => ({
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
