import { describe, it, expect, vi } from 'vitest'
import { fireEvent, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/mocks/server'
import userEvent from '@testing-library/user-event'
import { renderWithProviders } from '@/test/test-utils'
import { GameListItem } from '../GameListItem'
import { createGameResponse } from '@/test/mocks/fixtures'

describe('GameListItem', () => {
  it('대국자 이름과 레이팅을 표시한다', () => {
    const game = createGameResponse({
      white: { name: 'Alice', rating: 1500 },
      black: { name: 'Bob', rating: 1400 },
    })
    const { container } = renderWithProviders(<GameListItem game={game} />)

    expect(container.textContent).toContain('Alice')
    expect(container.textContent).toContain('1500')
    expect(container.textContent).toContain('Bob')
    expect(container.textContent).toContain('1400')
  })

  it('오프닝 이름을 표시한다', () => {
    const game = createGameResponse({
      opening: { eco: 'B20', name: 'Sicilian Defense' },
    })
    renderWithProviders(<GameListItem game={game} />)

    expect(screen.getByText(/Sicilian Defense/)).toBeInTheDocument()
  })

  it('오프닝이 없으면 "오프닝 정보 없음"을 표시한다', () => {
    const game = createGameResponse({ opening: null })
    renderWithProviders(<GameListItem game={game} />)

    expect(screen.getByText(/오프닝 정보 없음/)).toBeInTheDocument()
  })

  it('결과는 보드 밑 띠로 보여준다 (소유자 관점 승리·패배·무승부)', () => {
    const owned = { ownerUsername: 'alice', white: { name: 'Alice', rating: 1500 } }
    const { unmount } = renderWithProviders(<GameListItem game={createGameResponse({ ...owned, result: '1-0' })} />)
    expect(screen.getByRole('img', { name: '승리' })).toBeInTheDocument()
    unmount()

    renderWithProviders(<GameListItem game={createGameResponse({ ...owned, result: '0-1' })} />)
    expect(screen.getByRole('img', { name: '패배' })).toBeInTheDocument()
  })

  it('무승부 띠', () => {
    renderWithProviders(<GameListItem game={createGameResponse({ result: '1/2-1/2' })} />)
    expect(screen.getByRole('img', { name: '무승부' })).toBeInTheDocument()
  })

  it('소유자가 없는 게임은 승패 대신 "백 승"처럼 읽힌다', () => {
    renderWithProviders(<GameListItem game={createGameResponse({ ownerUsername: '', result: '1-0' })} />)
    expect(screen.getByRole('img', { name: '백 승' })).toBeInTheDocument()
  })

  it('시간 분류는 그림과 시간으로, 울트라불릿은 불릿 그림에 울트라불릿 이름', () => {
    const { unmount } = renderWithProviders(<GameListItem game={createGameResponse({ timeControl: { time: '10+0', category: 'RAPID' } })} />)
    expect(screen.getByRole('img', { name: '래피드' })).toBeInTheDocument()
    expect(screen.getByText('10+0')).toBeInTheDocument()
    unmount()

    renderWithProviders(<GameListItem game={createGameResponse({ timeControl: { time: '1/4+0', category: 'ULTRABULLET' } })} />)
    expect(screen.getByRole('img', { name: '울트라불릿' })).toBeInTheDocument()
  })

  it('앞 행과 같은 날이면 날짜 칸을 비운다', () => {
    const game = createGameResponse({ playedAt: '2025-04-10T12:00:00Z' })
    const { unmount } = renderWithProviders(<GameListItem game={game} />)
    expect(screen.getByTitle(/월 \d+일/)).toBeInTheDocument()
    unmount()

    renderWithProviders(<GameListItem game={game} hideDate />)
    expect(screen.queryByTitle(/월 \d+일/)).not.toBeInTheDocument()
  })

  it('선택 모드에서는 행이 체크박스가 되고, 누르면 onToggleSelect를 호출한다', async () => {
    const user = userEvent.setup()
    const onToggle = vi.fn()
    renderWithProviders(<GameListItem game={createGameResponse()} selecting selected={false} onToggleSelect={onToggle} />)

    expect(screen.queryByRole('link')).not.toBeInTheDocument()
    await user.click(screen.getByRole('checkbox'))

    expect(onToggle).toHaveBeenCalledOnce()
  })

  it('선택 모드가 아니면 체크박스 없이 복기 화면 링크다', () => {
    renderWithProviders(<GameListItem game={createGameResponse({ id: '42' })} />)

    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
    expect(screen.getByRole('link')).toHaveAttribute('href', '/games/42')
  })

  describe('분석 요약', () => {
    const side = (acpl: number | null, blunder = 0, mistake = 0) => ({ brilliant: 0, blunder, mistake, inaccuracy: 0, acpl })

    it('분석 안 된 게임은 cp loss·블런더/실수 칸이 "—"(분석 전)', () => {
      renderWithProviders(<GameListItem game={createGameResponse()} />)
      expect(screen.getAllByTitle('분석 전')).toHaveLength(2)
    })

    it('분석된 게임은 내(소유자) 쪽 cp loss와 블런더·실수 개수를 보여준다', () => {
      const game = createGameResponse({
        ownerUsername: 'bob',
        white: { name: 'alice', rating: 1500 },
        black: { name: 'bob', rating: 1400 },
        analysisSummary: { depth: 18, white: side(16, 0, 1), black: side(60, 2, 1) },
      })
      const { container } = renderWithProviders(<GameListItem game={game} />)

      expect(screen.getByTitle('cp loss 60 — 짧을수록 좋습니다')).toHaveTextContent('60')
      expect(container).toHaveTextContent('블런더2')
      expect(container).toHaveTextContent('실수1')
    })

    it('개수가 0이어도 흐리게 하지 않고 숫자로 보여준다', () => {
      const game = createGameResponse({ analysisSummary: { depth: 18, white: side(12), black: side(30) } })
      const { container } = renderWithProviders(<GameListItem game={game} />)
      expect(container).toHaveTextContent('블런더0')
    })

    it('소유자가 없는 게임은 백·흑 cp loss를 함께 표시한다', () => {
      const game = createGameResponse({
        ownerUsername: '',
        analysisSummary: { depth: 18, white: side(16), black: side(null) },
      })
      const { container } = renderWithProviders(<GameListItem game={game} />)

      expect(container).toHaveTextContent('백 16')
      expect(container).toHaveTextContent('흑 —')
    })
  })

  describe('폴더', () => {
    const FOLDERS = [
      { id: 'f1', name: '시실리안 연구', gameCount: 1 },
      { id: 'f2', name: '토너먼트', gameCount: 0 },
    ]

    it('들어 있는 폴더는 폴더 그림으로 (이름은 마우스를 올리면), 2개 이상이면 개수', () => {
      const { unmount } = renderWithProviders(<GameListItem game={createGameResponse({ folders: [{ id: 'f1', name: '시실리안 연구' }] })} />)
      expect(screen.getByLabelText('폴더 시실리안 연구')).toHaveAttribute('title', '시실리안 연구')
      unmount()

      renderWithProviders(<GameListItem game={createGameResponse({ folders: [{ id: 'f1', name: '시실리안 연구' }, { id: 'f2', name: '토너먼트' }] })} />)
      expect(screen.getByLabelText('폴더 시실리안 연구, 토너먼트')).toHaveTextContent('2')
    })

    it('우클릭하면 폴더 목록(들어 있는 폴더는 체크)이 뜨고, 체크 안 된 폴더를 누르면 넣는다', async () => {
      const game = createGameResponse({ id: 'g1', folders: [{ id: 'f1', name: '시실리안 연구' }] })
      let added: unknown
      server.use(
        http.get('/api/folders', () => HttpResponse.json(FOLDERS)),
        http.post('/api/folders/f2/games', async ({ request }) => { added = await request.json(); return new HttpResponse(null, { status: 204 }) }),
      )
      renderWithProviders(<GameListItem game={game} />)

      fireEvent.contextMenu(screen.getByRole('link'))
      expect(await screen.findByRole('menuitemcheckbox', { name: '시실리안 연구' })).toHaveAttribute('aria-checked', 'true')
      await userEvent.click(screen.getByRole('menuitemcheckbox', { name: '토너먼트' }))

      await waitFor(() => expect(added).toEqual(['g1']))
    })

    it('체크된 폴더를 누르면 뺀다', async () => {
      const game = createGameResponse({ id: 'g1', folders: [{ id: 'f1', name: '시실리안 연구' }] })
      let removed: unknown
      server.use(
        http.get('/api/folders', () => HttpResponse.json(FOLDERS)),
        http.delete('/api/folders/f1/games', async ({ request }) => { removed = await request.json(); return new HttpResponse(null, { status: 204 }) }),
      )
      renderWithProviders(<GameListItem game={game} />)

      fireEvent.contextMenu(screen.getByRole('link'))
      await userEvent.click(await screen.findByRole('menuitemcheckbox', { name: '시실리안 연구' }))

      await waitFor(() => expect(removed).toEqual(['g1']))
    })
  })

  describe('애칭·메모', () => {
    it('애칭이 있으면 첫 줄에 보여주고, 메모는 내용 없이 있다는 표시만 한다', () => {
      renderWithProviders(<GameListItem game={createGameResponse({ nickname: '에버그린', memo: '퀸 희생으로 메이트' })} />)
      expect(screen.getByText('에버그린')).toBeInTheDocument()
      expect(screen.getByLabelText('메모 있음')).toBeInTheDocument()
      expect(screen.queryByText(/퀸 희생으로 메이트/)).not.toBeInTheDocument()
    })
  })

  describe('우클릭 → 게임 이름 변경', () => {
    function setup(game = createGameResponse({ id: 'g1', nickname: '에버그린', memo: '기존 메모' })) {
      const bodies: unknown[] = []
      server.use(
        http.get('/api/folders', () => HttpResponse.json([])),
        http.put('/api/games/g1/note', async ({ request }) => {
          const body = await request.json()
          bodies.push(body)
          return HttpResponse.json(body)
        }),
      )
      renderWithProviders(<GameListItem game={game} />)
      return bodies
    }

    it('기존 이름이 채워진 창에서 바꿔 저장한다 (메모는 기존 값 유지)', async () => {
      const bodies = setup()
      fireEvent.contextMenu(screen.getByRole('link'))
      await userEvent.click(await screen.findByRole('menuitem', { name: '게임 이름 변경' }))

      const input = screen.getByLabelText('게임 이름')
      expect(input).toHaveValue('에버그린')
      await userEvent.clear(input)
      await userEvent.type(input, '에버그린 게임')
      await userEvent.click(screen.getByRole('button', { name: '저장' }))

      await waitFor(() => expect(bodies).toEqual([{ nickname: '에버그린 게임', memo: '기존 메모' }]))
    })

    it('이름을 비우고 저장하면 이름을 지운다', async () => {
      const bodies = setup()
      fireEvent.contextMenu(screen.getByRole('link'))
      await userEvent.click(await screen.findByRole('menuitem', { name: '게임 이름 변경' }))
      await userEvent.clear(screen.getByLabelText('게임 이름'))
      await userEvent.click(screen.getByRole('button', { name: '저장' }))

      await waitFor(() => expect(bodies).toEqual([{ nickname: '', memo: '기존 메모' }]))
    })

    it('메뉴에서 이름 변경 아래에 "폴더에 추가" 구역이 이어진다', async () => {
      setup()
      fireEvent.contextMenu(screen.getByRole('link'))
      await screen.findByRole('menuitem', { name: '게임 이름 변경' })
      expect(screen.getByRole('separator')).toBeInTheDocument()
      expect(screen.getByText('폴더에 추가')).toBeInTheDocument()
    })
  })
})
