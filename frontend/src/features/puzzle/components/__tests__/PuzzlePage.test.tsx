import { describe, expect, it, vi } from 'vitest'
import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderWithProviders } from '@/test/test-utils'
import { server } from '@/test/mocks/server'
import { createPuzzle, createPuzzleThemeCounts } from '@/test/mocks/fixtures'
import { PuzzlePage } from '../PuzzlePage'
import type { RandomPuzzleResponse } from '../../types/puzzle'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 포지션 전환 애니메이션에서 throw → 포지션·방향만 노출하는 대역.
// 마지막으로 받은 옵션을 남겨 두고 onPieceDrop 으로 수를 둔다. 수 판정 세부는 puzzleSession 테스트가 맡는다.
interface BoardOptions {
  position: string
  boardOrientation: string
  onPieceDrop?: (args: { sourceSquare: string; targetSquare: string | null }) => boolean
}
const board = vi.hoisted(() => ({ options: null as BoardOptions | null }))
vi.mock('react-chessboard', () => ({
  Chessboard: ({ options }: { options: BoardOptions }) => {
    board.options = options
    return <div data-testid="chessboard" data-position={options.position} data-orientation={options.boardOrientation} />
  },
}))

function drop(from: string, to: string) {
  act(() => {
    board.options?.onPieceDrop?.({ sourceSquare: from, targetSquare: to })
  })
}

/** 보드 칸 위 정답/오답 표시 ("good:c7" 등, 없으면 null) */
function boardMarker() {
  return screen.getByTestId('chessboard').parentElement?.getAttribute('data-marker') ?? null
}

type RandomBody = Omit<RandomPuzzleResponse, 'remainingCount'> & { remainingCount?: number }

/** random 요청의 쿼리스트링·방문자 헤더와 결과 기록 요청을 남기며 응답 */
function mockPuzzles(respond: (params: URLSearchParams) => RandomBody, themes = createPuzzleThemeCounts(2, { FORK: 1, SKEWER: 1 })) {
  const requests: URLSearchParams[] = []
  const visitorIds: (string | null)[] = []
  const attempts: { puzzleId: string; visitorId: string | null; body: unknown }[] = []
  server.use(
    http.get('/api/puzzles/random', ({ request }) => {
      const params = new URL(request.url).searchParams
      requests.push(params)
      visitorIds.push(request.headers.get('X-Visitor-Id'))
      const body = respond(params)
      return HttpResponse.json({ remainingCount: body.totalCount, ...body })
    }),
    http.get('/api/puzzles/themes', () => HttpResponse.json(themes)),
    http.post('/api/puzzles/:id/attempts', async ({ request, params }) => {
      attempts.push({
        puzzleId: String(params.id),
        visitorId: request.headers.get('X-Visitor-Id'),
        body: await request.json(),
      })
      return new HttpResponse(null, { status: 204 })
    }),
  )
  return Object.assign(requests, { visitorIds, attempts })
}

describe('PuzzlePage', () => {
  it('보드 옆 패널에 상대·진행·기보를 보여주고, 내 색 안내·진행 문구·테마 칩·테마는 없다', async () => {
    const requests = mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))

    renderWithProviders(<PuzzlePage />)

    const panel = await screen.findByRole('complementary', { name: '퍼즐 패널' })
    expect(panel).toHaveTextContent('vs Sukhsahej_1 (1620)')
    expect(within(panel).getByRole('img', { name: '내 수 0/2' })).toBeInTheDocument()
    // 기보: 게임 수순 + 상대의 실수(기보 기호)
    expect(screen.getByLabelText('기보')).toHaveTextContent('1.Nd5Ke8??')
    // 내 색이 아래 (백 퍼즐)
    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2')
    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-orientation', 'white')
    expect(boardMarker()).toBeNull()

    // 빠진 것들: 페이지 제목, "백으로 두세요", 진행 문구, 테마 칩
    expect(screen.queryByRole('heading', { name: '전술 퍼즐' })).not.toBeInTheDocument()
    expect(screen.queryByText(/으로 두세요/)).not.toBeInTheDocument()
    expect(screen.queryByText('최선의 수를 찾아보세요.')).not.toBeInTheDocument()
    expect(screen.queryByRole('group', { name: '테마 골라 풀기' })).not.toBeInTheDocument()
    expect(requests[0].get('theme')).toBeNull()
    // 실패·결과는 아직 없다
    expect(within(panel).queryByRole('status')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('퍼즐 결과')).not.toBeInTheDocument()
    // 브라우저 방문자 ID 를 헤더로 보낸다
    expect(requests.visitorIds[0]).toMatch(/^[0-9a-f-]{36}$/)
  })

  it('흑 퍼즐이면 흑이 아래', async () => {
    mockPuzzles(() => ({ puzzle: createPuzzle({ color: 'BLACK' }), totalCount: 1 }))

    renderWithProviders(<PuzzlePage />)

    expect(await screen.findByTestId('chessboard')).toHaveAttribute('data-orientation', 'black')
  })

  it('틀리면 칸에 ✗, 패널엔 "실패"만 나오고, 그 순간 FAILED 로 기록한다', async () => {
    const requests = mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))
    renderWithProviders(<PuzzlePage />)
    const panel = await screen.findByRole('complementary', { name: '퍼즐 패널' })

    drop('d5', 'f6')

    expect(boardMarker()).toBe('bad:f6')
    expect(within(panel).getByRole('status')).toHaveTextContent(/^실패$/)
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0].body).toEqual({ outcome: 'FAILED', hintUsed: false })

    // 틀린 수는 되돌아가고 표시도 사라지지만, 실패는 남는다
    await waitFor(() => expect(boardMarker()).toBeNull())
    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2')
    expect(within(panel).getByRole('status')).toHaveTextContent(/^실패$/)
  })

  it('맞는 수엔 칸에 ✓, 상대가 응수하고, 끝까지 풀면 정답 — 힌트를 썼으면 "힌트 사용"', async () => {
    const requests = mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)
    const panel = await screen.findByRole('complementary', { name: '퍼즐 패널' })

    await user.click(within(panel).getByRole('button', { name: '힌트' }))
    expect(within(panel).getByRole('button', { name: '힌트' })).toBeDisabled()
    expect(panel).toHaveTextContent('힌트 사용')

    drop('d5', 'c7')
    expect(boardMarker()).toBe('good:c7')
    // 상대 응수(Ke7) 뒤 내 차례
    await waitFor(() => expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^r7\/2N1k3\//))
    expect(boardMarker()).toBeNull()
    expect(within(panel).getByRole('img', { name: '내 수 1/2' })).toBeInTheDocument()

    drop('c7', 'a8')

    const result = await screen.findByLabelText('퍼즐 결과')
    expect(within(result).getByRole('status')).toHaveTextContent('정답')
    expect(within(result).getByRole('status')).toHaveTextContent('힌트 사용')
    expect(boardMarker()).toBe('good:a8')
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0].body).toEqual({ outcome: 'SOLVED', hintUsed: true })
    expect(within(panel).getByRole('button', { name: /다음 퍼즐/ })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: /다시 풀기/ })).toBeInTheDocument()
  })

  it('정답 보기를 누르면 정답을 재생한 뒤 결과(실패·실전 여부·정답 수순·테마·원본 게임)를 공개하고, 결과를 한 번 기록한다', async () => {
    const requests = mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)

    await user.click(await screen.findByRole('button', { name: /정답 보기/ }))

    const result = await screen.findByLabelText('퍼즐 결과', {}, { timeout: 4000 })
    // 정답 마지막 수(Nxa8)까지 재생된 포지션, 기보에도 이어 붙는다. 재생한 수엔 ✓ 가 없다
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^N7\//)
    expect(screen.getByLabelText('기보')).toHaveTextContent('2.Nc7+Ke73.Nxa8')
    expect(boardMarker()).toBeNull()
    expect(within(result).getByRole('status')).toHaveTextContent(/^실패$/)
    expect(within(result).getByText('실전에서 놓친 수')).toBeInTheDocument()
    expect(result).toHaveTextContent('실전: 2.Kf2')
    expect(within(result).getByText('2.Nc7+ Ke7 3.Nxa8')).toBeInTheDocument()
    expect(within(result).getByRole('link', { name: /원본 게임에서 보기/ })).toHaveAttribute(
      'href',
      '/games/351049825678000128?move=1',
    )
    // 틀리지 않고 정답을 봤다 → REVEALED, 같은 방문자 ID 로
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0]).toEqual({
      puzzleId: '7',
      visitorId: requests.visitorIds[0],
      body: { outcome: 'REVEALED', hintUsed: false },
    })
  })

  it('결과의 테마 태그에 마우스를 올리면 설명이 뜬다', async () => {
    mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)
    await user.click(await screen.findByRole('button', { name: /정답 보기/ }))
    await screen.findByLabelText('퍼즐 결과', {}, { timeout: 4000 })

    expect(screen.queryByRole('tooltip')).not.toBeInTheDocument()
    const tag = screen.getByRole('button', { name: '포크' })
    await user.hover(tag)

    expect(screen.getByRole('tooltip')).toHaveTextContent('한 기물이 두 목표를 동시에 노려요')
    await user.unhover(tag)
    expect(screen.queryByRole('tooltip')).not.toBeInTheDocument()
  })

  it('풀고 나면 기보의 수를 눌러 그 포지션을 본다', async () => {
    // 시작 포지션부터 재생되는 실제 수순: 1.e4 e5 2.Nf3 Nc6 3.Bc4 Nd4??
    const puzzle = createPuzzle({
      fen: 'r1bqkbnr/pppp1ppp/8/4p3/2BnP3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4',
      lastMove: 'c6d4',
      lastMoveSan: 'Nd4',
      solution: ['f3e5'],
      moveIndex: 6,
      history: ['e4', 'e5', 'Nf3', 'Nc6', 'Bc4', 'Nd4'],
    })
    mockPuzzles(() => ({ puzzle, totalCount: 1 }))
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)

    // 풀기 전에는 눌러도 이동하지 않는다 (버튼이 아님)
    await screen.findByRole('complementary', { name: '퍼즐 패널' })
    expect(screen.queryByRole('button', { name: 'Nf3' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /정답 보기/ }))
    await screen.findByLabelText('퍼즐 결과', {}, { timeout: 4000 })

    await user.click(screen.getByRole('button', { name: 'Nf3' }))
    expect(screen.getByTestId('chessboard')).toHaveAttribute(
      'data-position',
      'rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2',
    )

    // → 키로 한 수씩, 마지막 수까지 가면 현재 포지션
    await user.keyboard('{ArrowRight}')
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^r1bqkbnr\/pppp1ppp\/2n5/)
  })

  it('건너뛰기는 방금 퍼즐을 빼고 새로 받는다', async () => {
    const requests = mockPuzzles((params) => ({
      puzzle: createPuzzle({ id: params.get('exclude') === '7' ? '8' : '7' }),
      totalCount: 2,
    }))
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)

    await user.click(await screen.findByRole('button', { name: '건너뛰기' }))

    await waitFor(() => expect(requests).toHaveLength(2))
    expect(requests[0].get('exclude')).toBeNull()
    expect(requests[1].get('exclude')).toBe('7')
  })

  it('퍼즐이 하나도 없으면 게임 분석을 안내한다', async () => {
    mockPuzzles(() => ({ puzzle: null, totalCount: 0 }), createPuzzleThemeCounts(0))

    renderWithProviders(<PuzzlePage />)

    expect(await screen.findByText('아직 퍼즐이 없어요')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '내 게임 보러 가기' })).toHaveAttribute('href', '/games')
  })

  it('다 풀었으면 안내하고, "푼 퍼즐 다시 풀기"로 푼 퍼즐도 받는다', async () => {
    const requests = mockPuzzles((params) =>
      params.get('includeSolved') === 'true'
        ? { puzzle: createPuzzle(), totalCount: 2, remainingCount: 0 }
        : { puzzle: null, totalCount: 2, remainingCount: 0 },
    )
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)

    expect(await screen.findByText('모든 퍼즐을 풀었어요')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '푼 퍼즐 다시 풀기' }))

    expect(await screen.findByRole('complementary', { name: '퍼즐 패널' })).toBeInTheDocument()
    expect(requests.at(-1)?.get('includeSolved')).toBe('true')
    expect(screen.getByText('푼 퍼즐도 함께 나와요.')).toBeInTheDocument()

    // 안 푼 퍼즐만 풀기로 돌아가면 다시 완료 안내
    await user.click(screen.getByRole('button', { name: '안 푼 퍼즐만 풀기' }))
    expect(await screen.findByText('모든 퍼즐을 풀었어요')).toBeInTheDocument()
  })

  it('불러오기에 실패하면 다시 시도할 수 있다', async () => {
    server.use(http.get('/api/puzzles/random', () => HttpResponse.json({ message: 'boom' }, { status: 500 })))

    renderWithProviders(<PuzzlePage />)

    expect(await screen.findByText('퍼즐을 불러오지 못했습니다.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeInTheDocument()
  })
})
