import { describe, it, expect } from 'vitest'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { ImportPage } from '../ImportPage'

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

    await user.click(screen.getByText('기간 지정 (선택사항)'))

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

      expect(await screen.findByText('42초 뒤에 다시 가져올 수 있습니다.')).toBeInTheDocument()
      expect(screen.getByText('가져오기 시작')).toBeDisabled()
    })

    it('가져온 게임이 있으면 그 시각 이후만 가져온다고 알린다', async () => {
      server.use(
        http.get('/api/games/import/status', () =>
          HttpResponse.json({ latestGameAt: '2026-12-10T12:30:00Z', cooldownRemainingSeconds: 0 }),
        ),
      )
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)

      await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'testuser')

      expect(await screen.findByText(/이후 게임만 가져옵니다\./)).toBeInTheDocument()
      expect(screen.getByText(/마지막으로 가져온 게임 다음부터 순서대로 가져옵니다/)).toBeInTheDocument()
      expect(screen.getByText('가져오기 시작')).not.toBeDisabled()
    })

    it('처음 가져오는 닉네임이면 안내와 쿨다운이 없다', async () => {
      const user = userEvent.setup()
      renderWithProviders(<ImportPage />)

      await user.type(screen.getByPlaceholderText('lichess.org 닉네임'), 'newbie')
      await new Promise((r) => setTimeout(r, 500))

      expect(screen.queryByText(/이후 게임만 가져옵니다/)).not.toBeInTheDocument()
      expect(screen.getByText('최신 경기부터 가져옵니다. 이미 가져온 경기는 자동으로 건너뜁니다.')).toBeInTheDocument()
      expect(screen.queryByText(/초 뒤에 다시 가져올 수 있습니다/)).not.toBeInTheDocument()
      expect(screen.getByText('가져오기 시작')).not.toBeDisabled()
    })
  })
})
