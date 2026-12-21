import { describe, it, expect } from 'vitest'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderWithProviders } from '@/test/test-utils'
import { server } from '@/test/mocks/server'
import { createGameResponse, createPagedResponse } from '@/test/mocks/fixtures'
import { GameListPage } from '../GameListPage'

const games = [
  createGameResponse({ id: '1', white: { name: 'testuser', rating: 1500 }, black: { name: 'opponent1', rating: 1400 }, result: '1-0', ownerUsername: 'testuser' }),
  createGameResponse({ id: '2', white: { name: 'opponent2', rating: 1600 }, black: { name: 'testuser', rating: 1500 }, result: '0-1', ownerUsername: 'testuser' }),
  createGameResponse({ id: '3', result: '1/2-1/2', ownerUsername: 'testuser' }),
]

describe('GameListPage', () => {
  it('게임 목록을 렌더링한다', async () => {
    server.use(
      http.get('/api/games', () => HttpResponse.json(createPagedResponse(games, { totalElements: 3 }))),
    )

    const { container } = renderWithProviders(<GameListPage />)

    await waitFor(() => {
      expect(container.textContent).toContain('opponent1')
    })
    expect(container.textContent).toContain('opponent2')
  })

  it('로딩 중 스피너를 표시한다', () => {
    server.use(
      http.get('/api/games', () => new Promise(() => {})), // never resolves
    )

    const { container } = renderWithProviders(<GameListPage />)
    expect(container.querySelector('.animate-spin')).toBeInTheDocument()
  })

  it('에러 시 에러 메시지를 표시한다', async () => {
    server.use(
      http.get('/api/games', () => HttpResponse.json({ message: 'Error' }, { status: 500 })),
    )

    renderWithProviders(<GameListPage />)

    await waitFor(() => {
      expect(screen.getByText('게임 목록을 불러오지 못했습니다.')).toBeInTheDocument()
    })
  })

  it('빈 목록일 때 안내 메시지를 표시한다', async () => {
    server.use(
      http.get('/api/games', () => HttpResponse.json(createPagedResponse([]))),
    )

    renderWithProviders(<GameListPage />)

    await waitFor(() => {
      expect(screen.getByText('아직 가져온 게임이 없습니다.')).toBeInTheDocument()
    })
  })

  it('"선택"을 누르면 선택 줄로 바뀌고, 이 페이지 전체 선택으로 모든 게임을 고른다', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/games', () => HttpResponse.json(createPagedResponse(games, { totalElements: 3 }))),
    )

    const { container } = renderWithProviders(<GameListPage />)

    await waitFor(() => {
      expect(container.textContent).toContain('opponent1')
    })

    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '선택' }))
    await user.click(screen.getByRole('checkbox', { name: '이 페이지 전체 선택' }))

    expect(screen.getByText('3개 선택')).toBeInTheDocument()
    // 선택 해제하면 필터 줄로 돌아온다
    await user.click(screen.getByRole('button', { name: '선택 해제' }))
    expect(screen.getByRole('radiogroup', { name: '결과' })).toBeInTheDocument()
  })

  it('페이지네이션 정보를 표시한다', async () => {
    server.use(
      http.get('/api/games', () =>
        HttpResponse.json(createPagedResponse(games, { totalElements: 50, totalPages: 3, page: 0, size: 20, hasNext: true })),
      ),
    )

    renderWithProviders(<GameListPage />)

    await waitFor(() => {
      expect(screen.getByText('50개 중 1–20')).toBeInTheDocument()
    })
    expect(screen.getByRole('button', { name: '이전' })).toBeDisabled()
    expect(screen.getByRole('button', { name: '다음' })).not.toBeDisabled()
    expect(screen.getByRole('button', { name: '1' })).toHaveAttribute('aria-current', 'page')
  })

  it('게임 가져오기 링크를 표시한다', () => {
    server.use(
      http.get('/api/games', () => HttpResponse.json(createPagedResponse([]))),
    )

    renderWithProviders(<GameListPage />)
    expect(screen.getByText('게임 가져오기')).toBeInTheDocument()
  })

  it('가져온 게임이 하나도 없으면 필터 줄 없이 가져오기를 안내한다', async () => {
    server.use(http.get('/api/games', () => HttpResponse.json(createPagedResponse([]))))
    renderWithProviders(<GameListPage />)

    expect(await screen.findByText('lichess나 chess.com 닉네임으로 내 게임을 가져올 수 있습니다.')).toBeInTheDocument()
    expect(screen.queryByRole('radiogroup', { name: '결과' })).not.toBeInTheDocument()
  })

  it('모든 게임 맨 위에 가장 최근 게임을 크게 보여준다 (첫 쪽, 필터 없을 때)', async () => {
    server.use(http.get('/api/games', () => HttpResponse.json(createPagedResponse(games, { totalElements: 3 }))))
    renderWithProviders(<GameListPage />)

    const spotlight = await screen.findByRole('region', { name: '가장 최근 게임' })
    expect(spotlight).toHaveTextContent('testuser vs opponent1')
    expect(within(spotlight).getByRole('link', { name: '게임 복기' })).toHaveAttribute('href', '/games/1')

    await userEvent.click(screen.getByRole('radio', { name: '승리' }))
    await waitFor(() => expect(screen.queryByRole('region', { name: '가장 최근 게임' })).not.toBeInTheDocument())
  })

  it('플랫폼·상대 레이팅은 슬라이더 버튼을 눌러야 보인다', async () => {
    server.use(http.get('/api/games', () => HttpResponse.json(createPagedResponse(games, { totalElements: 3 }))))
    renderWithProviders(<GameListPage />)

    const more = await screen.findByRole('button', { name: '플랫폼·상대 레이팅' })
    expect(screen.queryByRole('radio', { name: 'Lichess' })).not.toBeInTheDocument()
    await userEvent.click(more)
    expect(screen.getByRole('radio', { name: 'Lichess' })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: 'Chess.com' })).toBeInTheDocument()
  })

  describe('결과·레이팅 필터', () => {
    // 요청된 쿼리스트링을 기록하는 핸들러
    function recordRequests(response = createPagedResponse(games, { totalElements: 3 })) {
      const urls: URL[] = []
      server.use(
        http.get('/api/games', ({ request }) => {
          urls.push(new URL(request.url))
          return HttpResponse.json(response)
        }),
      )
      return urls
    }

    it('결과 필터(패배)를 누르면 outcome=LOSS로 다시 조회한다', async () => {
      const urls = recordRequests()
      renderWithProviders(<GameListPage />)
      await userEvent.click(await screen.findByRole('radio', { name: '패배' }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('outcome')).toBe('LOSS'))
      expect(screen.getByRole('radio', { name: '패배' })).toHaveAttribute('aria-checked', 'true')
    })

    it('시간 버튼은 여러 개 누를 수 있고, 불릿은 울트라불릿까지 함께 조회한다', async () => {
      const urls = recordRequests()
      renderWithProviders(<GameListPage />)
      await userEvent.click(await screen.findByRole('button', { name: '불릿' }))
      await userEvent.click(screen.getByRole('button', { name: '블리츠' }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.getAll('timeCategory')).toEqual(['BULLET', 'ULTRABULLET', 'BLITZ']))
      expect(screen.getByRole('button', { name: '불릿' })).toHaveAttribute('aria-pressed', 'true')

      await userEvent.click(screen.getByRole('button', { name: '불릿' }))
      await waitFor(() => expect(urls.at(-1)?.searchParams.getAll('timeCategory')).toEqual(['BLITZ']))
    })

    it('"분석한 게임만"을 켜면 analyzed=true로 조회한다', async () => {
      const urls = recordRequests()
      renderWithProviders(<GameListPage />)
      await userEvent.click(await screen.findByRole('switch', { name: '분석한 게임만' }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('analyzed')).toBe('true'))
      expect(screen.getByRole('switch', { name: '분석한 게임만' })).toHaveAttribute('aria-checked', 'true')
    })

    it('상대 레이팅 구간을 고르면 ratingBand로 조회한다', async () => {
      const urls = recordRequests()
      renderWithProviders(<GameListPage />)
      await userEvent.click(await screen.findByRole('button', { name: '플랫폼·상대 레이팅' }))
      await userEvent.click(screen.getByRole('radio', { name: '1500–1799' }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('ratingBand')).toBe('FROM_1500_TO_1799'))
      expect(screen.getByRole('radiogroup', { name: '상대 레이팅' })).toBeInTheDocument()
    })

    it('"레이팅 없음"을 고를 수 있다', async () => {
      const urls = recordRequests()
      renderWithProviders(<GameListPage />)
      await userEvent.click(await screen.findByRole('button', { name: '플랫폼·상대 레이팅' }))
      await userEvent.click(screen.getByRole('radio', { name: '레이팅 없음' }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('ratingBand')).toBe('UNRATED'))
    })

    it('필터를 쓰면 조건에 맞는 게임 수와 초기화 버튼을 보여주고, 초기화하면 조건이 사라진다', async () => {
      const urls = recordRequests()
      renderWithProviders(<GameListPage />)
      await userEvent.click(await screen.findByRole('radio', { name: '승리' }))

      expect(await screen.findByText('조건에 맞는 게임 3개')).toBeInTheDocument()
      await userEvent.click(screen.getByRole('button', { name: '필터 초기화' }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('outcome')).toBeNull())
      expect(screen.queryByRole('button', { name: '필터 초기화' })).not.toBeInTheDocument()
    })

    it('필터 결과가 0개면 "가져온 게임 없음"이 아니라 조건에 맞는 게임이 없다고 안내한다', async () => {
      server.use(
        http.get('/api/games', ({ request }) =>
          HttpResponse.json(new URL(request.url).searchParams.has('outcome') ? createPagedResponse([]) : createPagedResponse(games, { totalElements: 3 })),
        ),
      )
      renderWithProviders(<GameListPage />)
      await userEvent.click(await screen.findByRole('radio', { name: '무승부' }))

      expect(await screen.findByText('조건에 맞는 게임이 없습니다.')).toBeInTheDocument()
      expect(screen.queryByText('아직 가져온 게임이 없습니다.')).not.toBeInTheDocument()
      // 안내 안의 필터 초기화로 바로 풀 수 있다
      expect(screen.getAllByRole('button', { name: '필터 초기화' })).toHaveLength(2)
    })
  })

  describe('LNB · 폴더', () => {
    const FOLDERS = [{ id: 'f1', name: '시실리안 연구', gameCount: 2 }]

    function setup() {
      const urls: URL[] = []
      let added: unknown
      server.use(
        http.get('/api/games', ({ request }) => { urls.push(new URL(request.url)); return HttpResponse.json(createPagedResponse(games, { totalElements: 3 })) }),
        http.get('/api/folders', () => HttpResponse.json(FOLDERS)),
        http.get('/api/games/openings', () =>
          HttpResponse.json([
            { family: 'Sicilian Defense', count: 5, variations: [{ variation: 'Open', count: 3 }, { variation: null, count: 2 }] },
          ]),
        ),
        http.post('/api/folders/f1/games', async ({ request }) => { added = await request.json(); return new HttpResponse(null, { status: 204 }) }),
      )
      renderWithProviders(<GameListPage />)
      return { urls, getAdded: () => added }
    }

    it('LNB에서 폴더를 고르면 folderId로 조회하고 제목이 폴더 이름이 된다', async () => {
      const { urls } = setup()
      await userEvent.click(await screen.findByRole('button', { name: /시실리안 연구\s*2/ }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('folderId')).toBe('f1'))
      expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('내 폴더›시실리안 연구')
      // 폴더를 고르면 제목 옆에 이름 변경·삭제 버튼, 가장 최근 게임은 없다
      expect(screen.getByRole('button', { name: '폴더 이름 변경' })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: '폴더 삭제' })).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: '가장 최근 게임' })).not.toBeInTheDocument()
    })

    it('오프닝을 고르면 목록 위에 그 오프닝 전체의 수순·전적·cp loss 평균이 나온다', async () => {
      const summaryUrls: URL[] = []
      server.use(
        http.get('/api/games/openings/summary', ({ request }) => {
          summaryUrls.push(new URL(request.url))
          return HttpResponse.json({
            family: 'Sicilian Defense',
            variation: 'Open',
            line: { fen: 'rnbqkbnr/pp2pppp/3p4/8/3pP3/5N2/PPP2PPP/RNBQKB1R w KQkq - 0 4', moves: ['e4', 'c5', 'Nf3', 'd6', 'd4', 'cxd4'] },
            wins: 2,
            draws: 0,
            losses: 1,
            analyzedCount: 2,
            avgAcpl: 37,
          })
        }),
      )
      setup()
      await userEvent.click(await screen.findByRole('button', { name: 'Sicilian Defense 바리에이션 펼치기' }))
      await userEvent.click(screen.getByRole('button', { name: /Open\s*3/ }))

      const header = await screen.findByRole('region', { name: '오프닝 전적' })
      expect(header).toHaveTextContent('1. e4 c5 2. Nf3 d6 3. d4 cxd4')
      expect(within(header).getByRole('img', { name: '승리 2, 무승부 0, 패배 1' })).toBeInTheDocument()
      expect(within(header).getByTitle('cp loss 37 — 짧을수록 좋습니다')).toBeInTheDocument()
      expect(summaryUrls.at(-1)?.searchParams.get('openingVariation')).toBe('Open')

      // 목록 필터를 바꿔도 머리판은 다시 부르지 않는다 (그 오프닝 전체 기준)
      const calls = summaryUrls.length
      await userEvent.click(screen.getByRole('radio', { name: '패배' }))
      await waitFor(() => expect(screen.getByRole('radio', { name: '패배' })).toHaveAttribute('aria-checked', 'true'))
      expect(summaryUrls).toHaveLength(calls)
    })

    it('LNB에서 오프닝 패밀리를 고르면 openingFamily로 조회하고 제목이 패밀리 이름이 된다', async () => {
      const { urls } = setup()
      await userEvent.click(await screen.findByRole('button', { name: /Sicilian Defense\s*5/ }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('openingFamily')).toBe('Sicilian Defense'))
      expect(urls.at(-1)?.searchParams.has('openingVariation')).toBe(false)
      expect(urls.at(-1)?.searchParams.has('openingBase')).toBe(false)
      expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Sicilian Defense')
    })

    it('바리에이션을 고르면 openingVariation으로 조회하고 제목이 "패밀리 › 바리에이션"가 된다', async () => {
      const { urls } = setup()
      await userEvent.click(await screen.findByRole('button', { name: 'Sicilian Defense 바리에이션 펼치기' }))
      await userEvent.click(screen.getByRole('button', { name: /Open\s*3/ }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('openingVariation')).toBe('Open'))
      expect(urls.at(-1)?.searchParams.get('openingFamily')).toBe('Sicilian Defense')
      expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Sicilian Defense›Open')
    })

    it('기본형을 고르면 openingBase=true로 조회하고 제목이 "패밀리 › 기본형"이 된다', async () => {
      const { urls } = setup()
      await userEvent.click(await screen.findByRole('button', { name: 'Sicilian Defense 바리에이션 펼치기' }))
      await userEvent.click(screen.getByRole('button', { name: /기본형\s*2/ }))

      await waitFor(() => expect(urls.at(-1)?.searchParams.get('openingBase')).toBe('true'))
      expect(urls.at(-1)?.searchParams.get('openingFamily')).toBe('Sicilian Defense')
      expect(urls.at(-1)?.searchParams.has('openingVariation')).toBe(false)
      expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Sicilian Defense›기본형')
    })

    it('게임을 선택하고 "폴더에 추가"로 한 번에 넣는다', async () => {
      const { getAdded } = setup()
      await userEvent.click(await screen.findByRole('button', { name: '선택' }))
      const checkboxes = screen.getAllByRole('checkbox')
      // [0] = 이 페이지 전체 선택, [1..] = 게임
      await userEvent.click(checkboxes[1])
      await userEvent.click(checkboxes[2])
      await userEvent.click(screen.getByRole('button', { name: '폴더에 추가' }))
      await userEvent.click(await screen.findByRole('menuitem', { name: '시실리안 연구' }))

      await waitFor(() => expect(getAdded()).toEqual(['1', '2']))
    })
  })
})
