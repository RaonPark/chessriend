import { describe, expect, it, vi } from 'vitest'
import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { renderWithProviders } from '@/test/test-utils'
import { server } from '@/test/mocks/server'
import { createMistakeCounts, createMistakePuzzle, createPuzzle, createPuzzleThemeCounts } from '@/test/mocks/fixtures'
import { PuzzlePage } from '../PuzzlePage'
import type { RandomPuzzleResponse } from '../../types/puzzle'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 포지션 전환 애니메이션에서 throw → 포지션·방향만 노출하는 대역.
// 마지막으로 받은 옵션을 남겨 두고 onPieceDrop 으로 수를 둔다. 수 판정 세부는 puzzleSession 테스트가 맡는다.
interface BoardOptions {
  position: string
  boardOrientation: string
  onSquareClick?: (args: { square: string }) => void
  onPieceDrop?: (args: { sourceSquare: string; targetSquare: string | null }) => boolean
}
const board = vi.hoisted(() => ({ options: null as BoardOptions | null }))
vi.mock('react-chessboard', async (importOriginal) => ({
  ...(await importOriginal<typeof import('react-chessboard')>()),
  Chessboard: ({ options }: { options: BoardOptions }) => {
    board.options = options
    return <div data-testid="chessboard" data-position={options.position} data-orientation={options.boardOrientation} />
  },
}))

// 분석 보드의 브라우저 Stockfish(WASM)는 jsdom 에서 띄우지 않는다 — 로딩 중인 엔진 대역
vi.mock('@/features/game/hooks/useStockfish', () => ({
  useStockfish: () => ({ isReady: false, evaluation: null, isEvaluating: false, evaluationFen: null, evaluate: () => {} }),
}))

function drop(from: string, to: string) {
  act(() => {
    board.options?.onPieceDrop?.({ sourceSquare: from, targetSquare: to })
  })
}

/** 기본 포크 퍼즐을 끝까지 맞게 풀어 결과가 나올 때까지 */
async function solveForkPuzzle() {
  renderWithProviders(<PuzzlePage />)
  await screen.findByRole('complementary', { name: '퍼즐 패널' })
  drop('d5', 'c7')
  await waitFor(() => expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^r7\/2N1k3\//))
  drop('c7', 'a8')
  await screen.findByLabelText('퍼즐 결과')
}

/** 보드 칸 위 정답/오답 표시 ("good:c7" 등, 없으면 null) */
function boardMarker() {
  return screen.getByTestId('chessboard').parentElement?.getAttribute('data-marker') ?? null
}

type RandomBody = Omit<RandomPuzzleResponse, 'remainingCount'> & { remainingCount?: number }

/** random 요청의 쿼리스트링·방문자 헤더와 결과 기록 요청을 남기며 응답 */
function mockPuzzles(
  respond: (params: URLSearchParams) => RandomBody,
  themes = createPuzzleThemeCounts(2, { FORK: 1, SKEWER: 1 }),
  mistakeCounts = createMistakeCounts({ blunder: [1, 1], mistake: [2, 2] }, { MIDDLEGAME: [1, 1], ENDGAME: [2, 2] }),
) {
  const requests: URLSearchParams[] = []
  const visitorIds: (string | null)[] = []
  const attempts: { puzzleId: string; visitorId: string | null; body: unknown }[] = []
  const mistakeCountRequests: (string | null)[] = []
  server.use(
    http.get('/api/puzzles/random', ({ request }) => {
      const params = new URL(request.url).searchParams
      requests.push(params)
      visitorIds.push(request.headers.get('X-Visitor-Id'))
      const body = respond(params)
      return HttpResponse.json({ remainingCount: body.totalCount, ...body })
    }),
    http.get('/api/puzzles/themes', () => HttpResponse.json(themes)),
    http.get('/api/puzzles/mistake-counts', ({ request }) => {
      mistakeCountRequests.push(request.headers.get('X-Visitor-Id'))
      return HttpResponse.json(mistakeCounts)
    }),
    http.post('/api/puzzles/:id/attempts', async ({ request, params }) => {
      attempts.push({
        puzzleId: String(params.id),
        visitorId: request.headers.get('X-Visitor-Id'),
        body: await request.json(),
      })
      return new HttpResponse(null, { status: 204 })
    }),
  )
  return Object.assign(requests, { visitorIds, attempts, mistakeCountRequests })
}

describe('PuzzlePage', () => {
  it('보드 옆 패널에 기보와 버튼(힌트·정답 보기·건너뛰기)을 보여주고, 상대·정답 길이·내 색 안내·진행 문구·테마는 없다', async () => {
    const requests = mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))

    renderWithProviders(<PuzzlePage />)

    const panel = await screen.findByRole('complementary', { name: '퍼즐 패널' })
    // 상대·레이팅·시간 분류·날짜와 정답 길이(내 수 n/m)는 드러내지 않는다
    expect(panel).not.toHaveTextContent('Sukhsahej_1')
    expect(panel).not.toHaveTextContent('래피드')
    expect(within(panel).queryByRole('img', { name: /내 수/ })).not.toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: '힌트' })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: '정답 보기' })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: '건너뛰기' })).toBeInTheDocument()
    expect(within(panel).queryByRole('button', { name: '분석' })).not.toBeInTheDocument()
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

    drop('d5', 'c7')
    expect(boardMarker()).toBe('good:c7')
    // 상대 응수(Ke7) 뒤 내 차례
    await waitFor(() => expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^r7\/2N1k3\//))
    expect(boardMarker()).toBeNull()

    drop('c7', 'a8')

    const result = await screen.findByLabelText('퍼즐 결과')
    expect(within(result).getByRole('status')).toHaveTextContent('정답')
    expect(within(result).getByRole('status')).toHaveTextContent('힌트 사용')
    expect(boardMarker()).toBe('good:a8')
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0].body).toEqual({ outcome: 'SOLVED', hintUsed: true })
    expect(within(panel).getByRole('button', { name: /다음 퍼즐/ })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: /다시 풀기/ })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: '분석' })).toBeInTheDocument()
    expect(within(panel).queryByRole('button', { name: '정답 보기' })).not.toBeInTheDocument()
  })

  it('정답 보기를 누르면 정답을 재생한 뒤 결과(실패·테마·내 실전과 비교·경기 보러 가기)를 공개하고, 결과를 한 번 기록한다', async () => {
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
    // 실전 수와 정답 첫 수를 나란히 — 정답 보기로 끝났으면 「이번에 찾은 수」가 아니라 「정답」
    const compare = within(result).getByRole('region', { name: '내 실전과 비교' })
    expect(compare).toHaveTextContent('래피드 · 2026.11.01')
    expect(within(compare).getByRole('button', { name: /실전에서 둔 수\s*2\.Kf2/ })).toHaveAttribute('aria-pressed', 'false')
    expect(within(compare).getByRole('button', { name: /^정답\s*2\.Nc7\+/ })).toBeInTheDocument()
    expect(within(compare).queryByText('실전에서도 같은 수를 뒀습니다.')).not.toBeInTheDocument()
    // 테마 태그 + 테마 설명
    expect(within(result).getByRole('button', { name: '포크' })).toBeInTheDocument()
    expect(compare).toHaveTextContent('포크 — 한 기물이 두 목표를 동시에 노립니다.')
    expect(within(result).getByText('정답 수순')).toBeInTheDocument()
    // 실전에서 놓친 퍼즐 → 정답 수순을 변형선으로 넣도록 line 을 넘긴다
    expect(within(result).getByRole('link', { name: '경기 보러 가기' })).toHaveAttribute(
      'href',
      '/games/351049825678000128?move=1&line=d5c7,e8e7,c7a8',
    )
    expect(screen.getByRole('button', { name: '분석' })).toBeInTheDocument()
    // 틀리지 않고 정답을 봤다 → REVEALED, 같은 방문자 ID 로
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0]).toEqual({
      puzzleId: '7',
      visitorId: requests.visitorIds[0],
      body: { outcome: 'REVEALED', hintUsed: false },
    })
  })

  it('실전에서 찾은 퍼즐이면 경기 보러 가기는 그 장면만 연다 (변형선 없이)', async () => {
    mockPuzzles(() => ({ puzzle: createPuzzle({ foundInGame: true, playedSan: 'Nc7+' }), totalCount: 2 }))
    await solveForkPuzzle()

    const result = screen.getByLabelText('퍼즐 결과')
    expect(within(result).getByRole('status')).toHaveTextContent(/^정답$/)
    expect(within(result).getByText('실전에서도 찾은 수입니다.')).toBeInTheDocument()
    expect(within(result).getByText('실전에서도 같은 수를 뒀습니다.')).toBeInTheDocument()
    expect(within(result).getByRole('link', { name: '경기 보러 가기' })).toHaveAttribute(
      'href',
      '/games/351049825678000128?move=1',
    )
  })

  it('풀고 나면 「내 실전과 비교」의 두 수를 눌러 보드와 기보를 바꿔 본다', async () => {
    mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))
    const user = userEvent.setup()
    await solveForkPuzzle()

    const result = screen.getByLabelText('퍼즐 결과')
    expect(within(result).getByText('실전에서 놓친 수를 찾았습니다.')).toBeInTheDocument()
    const gameMove = within(result).getByRole('button', { name: /실전에서 둔 수/ })
    const foundMove = within(result).getByRole('button', { name: /이번에 찾은 수\s*2\.Nc7\+/ })

    // 실전에서 둔 수: 그 수를 둔 장면, 기보도 실전 수순으로
    await user.click(gameMove)
    expect(gameMove).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', 'r3k3/8/8/3N4/8/8/5K2/8 b - - 2 2')
    expect(boardMarker()).toBeNull()
    expect(within(result).getByText('실전 기보')).toBeInTheDocument()
    expect(screen.getByLabelText('기보')).toHaveTextContent('2.Kf2')
    expect(screen.getByLabelText('기보')).not.toHaveTextContent('Nxa8')

    // 이번에 찾은 수: 정답 첫 수 뒤 장면 + 직접 찾았으니 ✓
    await user.click(foundMove)
    expect(foundMove).toHaveAttribute('aria-pressed', 'true')
    expect(gameMove).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^r3k3\/2N5\//)
    expect(boardMarker()).toBe('good:c7')
    expect(screen.getByLabelText('기보')).toHaveTextContent('3.Nxa8')

    // 다시 누르면 지금 장면(정답 끝)으로
    await user.click(foundMove)
    expect(foundMove).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^N7\//)
  })

  it('왼쪽 메뉴에서 테마를 고르면 그 테마 퍼즐만 받고, 제목과 진행률이 그 테마 기준으로 바뀐다', async () => {
    const requests = mockPuzzles(
      () => ({ puzzle: createPuzzle(), totalCount: 5 }),
      createPuzzleThemeCounts(5, { FORK: 4, SKEWER: 2 }, { remainingCount: 3, remaining: { FORK: 3, SKEWER: 0 } }),
    )
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)

    const nav = await screen.findByRole('navigation', { name: '퍼즐 분류' })
    expect(screen.getByRole('heading', { level: 1, name: '모든 퍼즐' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('progressbar', { name: '풀이 진행률' })).toHaveAttribute('aria-valuenow', '2'))
    expect(screen.getByText('2 / 5 완료')).toBeInTheDocument()

    await user.click(within(nav).getByRole('button', { name: /^포크/ }))

    expect(screen.getByRole('heading', { level: 1, name: '포크' })).toBeInTheDocument()
    await waitFor(() => expect(requests.at(-1)?.get('theme')).toBe('FORK'))
    expect(screen.getByText('1 / 4 완료')).toBeInTheDocument()
    expect(within(nav).getByRole('button', { name: /^포크/ })).toHaveAttribute('aria-current', 'true')
  })

  it('분석을 누르면 퍼즐 수순만 담은 분석 보드로 바뀌고, 양쪽 수를 두며 이어 보다가 ✕ 로 결과로 돌아온다', async () => {
    mockPuzzles(() => ({ puzzle: createPuzzle(), totalCount: 2 }))
    const user = userEvent.setup()
    await solveForkPuzzle()

    await user.click(screen.getByRole('button', { name: '분석' }))

    const analysis = screen.getByRole('complementary', { name: '퍼즐 분석 패널' })
    expect(screen.queryByRole('complementary', { name: '퍼즐 패널' })).not.toBeInTheDocument()
    expect(analysis).toHaveTextContent('Stockfish 로딩 중...')
    // 기보는 상대 실수 + 정답 수순만 (게임 앞 수순 Nd5 는 없다), 정답 마지막 수에서 시작
    const moves = within(analysis).getByLabelText('분석 기보')
    expect(moves).toHaveTextContent(/Ke8.*Nc7\+.*Ke7.*Nxa8/)
    expect(moves).not.toHaveTextContent('Nd5')
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^N7\//)
    expect(within(analysis).getByRole('link', { name: '경기 보러 가기' })).toHaveAttribute(
      'href',
      '/games/351049825678000128?move=1&line=d5c7,e8e7,c7a8',
    )
    expect(within(analysis).getByRole('button', { name: /다음 퍼즐/ })).toBeInTheDocument()

    // 상대(흑) 수도 둘 수 있다 — 정답 뒤에 이어 붙는다
    drop('e7', 'd6')
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^N7\/8\/3k4\//)
    expect(moves).toHaveTextContent('Kd6')

    // 수 넘기기: 이전 수 → 정답 끝, 상대 실수 칸 → 퍼즐 시작 장면
    await user.click(screen.getByRole('button', { name: '이전 수' }))
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^N7\/4k3\//)
    await user.click(within(moves).getByRole('button', { name: /^Ke8/ }))
    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2')
    await user.keyboard('{ArrowRight}')
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^r3k3\/2N5\//)

    await user.click(within(analysis).getByRole('button', { name: '분석 끝내기' }))

    expect(screen.getByRole('complementary', { name: '퍼즐 패널' })).toBeInTheDocument()
    expect(screen.getByLabelText('퍼즐 결과')).toBeInTheDocument()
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

    expect(screen.getByRole('tooltip')).toHaveTextContent('한 기물이 두 목표를 동시에 노립니다')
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

  it('프로모션은 고른 기물로 두고 채점한다 — 정답이 나이트면 퀸은 틀리고 나이트는 맞는다', async () => {
    // e8=N+ 가 c7 킹과 g7 퀸을 함께 노리는 장면 (퀸으로 바꾸면 놓친다)
    const fen = '8/2k1P1q1/8/8/8/8/8/7K w - - 0 1'
    mockPuzzles(() => ({ puzzle: createPuzzle({ fen, lastMove: 'd8c7', solution: ['e7e8n'] }), totalCount: 1 }))
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)
    await screen.findByRole('complementary', { name: '퍼즐 패널' })

    drop('e7', 'e8')
    expect(boardMarker()).toBeNull()
    await user.click(screen.getByRole('button', { name: '퀸' }))
    expect(boardMarker()).toBe('bad:e8')

    await waitFor(() => expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', fen), { timeout: 3000 })
    act(() => board.options?.onSquareClick?.({ square: 'e7' }))
    act(() => board.options?.onSquareClick?.({ square: 'e8' }))
    await user.click(screen.getByRole('button', { name: '나이트' }))

    expect(boardMarker()).toBe('good:e8')
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^4N3\//)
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

    expect(await screen.findByText('아직 퍼즐이 없습니다.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '내 게임 보러 가기' })).toHaveAttribute('href', '/games')
  })

  it('다 풀었으면 안내하고, "푼 퍼즐 다시 풀기"로 푼 퍼즐도 받는다 — 보드 위 안내 문구는 없다', async () => {
    const requests = mockPuzzles((params) =>
      params.get('includeSolved') === 'true'
        ? { puzzle: createPuzzle(), totalCount: 2, remainingCount: 0 }
        : { puzzle: null, totalCount: 2, remainingCount: 0 },
    )
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)

    expect(await screen.findByText('모든 퍼즐을 풀었습니다.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '푼 퍼즐 다시 풀기' }))

    expect(await screen.findByRole('complementary', { name: '퍼즐 패널' })).toBeInTheDocument()
    expect(requests.at(-1)?.get('includeSolved')).toBe('true')
    expect(screen.queryByText('푼 퍼즐도 함께 나옵니다.')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '안 푼 퍼즐만 풀기' })).not.toBeInTheDocument()
    // 왼쪽 메뉴의 스위치가 켜져 있다
    const toggle = screen.getByRole('switch', { name: '푼 퍼즐 포함' })
    expect(toggle).toHaveAttribute('aria-checked', 'true')

    // 스위치를 끄면 다시 완료 안내
    await user.click(toggle)
    expect(await screen.findByText('모든 퍼즐을 풀었습니다.')).toBeInTheDocument()
  })

  it('불러오기에 실패하면 다시 시도할 수 있다', async () => {
    server.use(http.get('/api/puzzles/random', () => HttpResponse.json({ message: 'boom' }, { status: 500 })))

    renderWithProviders(<PuzzlePage />)

    expect(await screen.findByText('퍼즐을 불러오지 못했습니다.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeInTheDocument()
  })
})

const MISTAKE_FEN = '8/1p3p2/p3k3/3pB3/1b1P2p1/6P1/PP3P2/5K2 b - - 2 28'

/** 「전술 | 내 실수」 — 넓은 화면(왼쪽 메뉴 위)·좁은 화면(본문 위) 세그먼트가 함께 그려져 있어 첫 번째를 누른다 */
async function chooseMode(user: ReturnType<typeof userEvent.setup>, label: '전술' | '내 실수') {
  await user.click(screen.getAllByRole('button', { name: label })[0])
}

/** 내 실수 탭으로 가서 그 퍼즐 장면이 보일 때까지 */
async function openMistakePuzzle(user: ReturnType<typeof userEvent.setup>, fen = MISTAKE_FEN) {
  renderWithProviders(<PuzzlePage />)
  await screen.findByRole('complementary', { name: '퍼즐 패널' })
  await chooseMode(user, '내 실수')
  await waitFor(() => expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', fen))
  return screen.getByRole('complementary', { name: '퍼즐 패널' })
}

/** 전술은 기본 포크 퍼즐, 내 실수(mode=MISTAKE)는 시안 장면 */
function byMode(mistake = createMistakePuzzle()) {
  return (params: URLSearchParams): RandomBody =>
    params.get('mode') === 'MISTAKE' ? { puzzle: mistake, totalCount: 3 } : { puzzle: createPuzzle(), totalCount: 2 }
}

describe('PuzzlePage — 내 실수', () => {
  it('「내 실수」를 고르면 내 실수 퍼즐을 받고, 보드 위 제목·진행 바 없이 왼쪽 메뉴가 종류별·장면별로 바뀐다', async () => {
    const requests = mockPuzzles(byMode())
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)
    await screen.findByRole('complementary', { name: '퍼즐 패널' })

    // 처음은 전술 — 내 실수 수는 아직 받지 않는다
    expect(screen.getAllByRole('button', { name: '전술' })[0]).toHaveAttribute('aria-pressed', 'true')
    expect(requests[0].get('mode')).toBeNull()
    expect(requests.mistakeCountRequests).toHaveLength(0)

    await chooseMode(user, '내 실수')

    await waitFor(() => expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', MISTAKE_FEN))
    expect(requests.at(-1)?.get('mode')).toBe('MISTAKE')
    expect(screen.getAllByRole('button', { name: '내 실수' })[0]).toHaveAttribute('aria-pressed', 'true')
    expect(requests.mistakeCountRequests[0]).toBe(requests.visitorIds[0])
    // 흑 장면이라 흑이 아래
    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-orientation', 'black')
    expect(screen.queryByRole('heading', { level: 1 })).not.toBeInTheDocument()
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()

    const nav = screen.getByRole('navigation', { name: '퍼즐 분류' })
    expect(await within(nav).findByRole('button', { name: /^모든 실수/ })).toHaveTextContent('모든 실수3')
    expect(within(nav).getByRole('button', { name: /^모든 실수/ })).toHaveAttribute('aria-current', 'true')
    expect(within(nav).getByRole('button', { name: /^블런더/ })).toHaveTextContent('블런더??1')
    expect(within(nav).getByRole('button', { name: /^실수/ })).toHaveTextContent('실수?2')
    expect(within(nav).getByRole('button', { name: /^미들게임/ })).toHaveTextContent('미들게임1')
    expect(within(nav).getByRole('button', { name: /^엔드게임/ })).toHaveTextContent('엔드게임2')
    // 퍼즐이 없는 장면은 숨기고, 테마는 없다
    expect(within(nav).queryByRole('button', { name: /^오프닝/ })).not.toBeInTheDocument()
    expect(within(nav).queryByRole('button', { name: /^포크/ })).not.toBeInTheDocument()
    expect(within(nav).getByRole('switch', { name: '푼 퍼즐 포함' })).toBeInTheDocument()

    // 풀 때는 기보와 버튼만 — 시작 직전 상대 수에 기보 기호가 없다
    const panel = screen.getByRole('complementary', { name: '퍼즐 패널' })
    expect(within(panel).queryByRole('status')).not.toBeInTheDocument()
    expect(within(panel).getByLabelText('기보')).toHaveTextContent(/28\.Be5…$/)
    expect(within(panel).getByLabelText('기보')).not.toHaveTextContent('?')
    expect(within(panel).getByRole('button', { name: '힌트' })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: '정답 보기' })).toBeInTheDocument()

    // 건너뛰기는 같은 종류에서 방금 퍼즐을 빼고
    await user.click(within(panel).getByRole('button', { name: '건너뛰기' }))
    await waitFor(() => expect(requests.at(-1)?.get('exclude')).toBe('21'))
    expect(requests.at(-1)?.get('mode')).toBe('MISTAKE')
  })

  it('종류·장면은 한 번에 하나만 골라 보내고, 전술로 돌아가면 테마 메뉴와 제목이 돌아온다', async () => {
    const requests = mockPuzzles(byMode())
    const user = userEvent.setup()
    await openMistakePuzzle(user)
    const nav = screen.getByRole('navigation', { name: '퍼즐 분류' })

    await user.click(await within(nav).findByRole('button', { name: /^블런더/ }))
    await waitFor(() => expect(requests.at(-1)?.get('classification')).toBe('blunder'))
    expect(requests.at(-1)?.get('phase')).toBeNull()
    expect(requests.at(-1)?.get('mode')).toBe('MISTAKE')
    expect(within(nav).getByRole('button', { name: /^블런더/ })).toHaveAttribute('aria-current', 'true')

    await user.click(within(nav).getByRole('button', { name: /^엔드게임/ }))
    await waitFor(() => expect(requests.at(-1)?.get('phase')).toBe('ENDGAME'))
    expect(requests.at(-1)?.get('classification')).toBeNull()
    expect(within(nav).getByRole('button', { name: /^블런더/ })).not.toHaveAttribute('aria-current')
    expect(within(nav).getByRole('button', { name: /^엔드게임/ })).toHaveAttribute('aria-current', 'true')

    await user.click(within(nav).getByRole('button', { name: /^모든 실수/ }))
    await waitFor(() => expect(requests.at(-1)?.get('phase')).toBeNull())
    expect(requests.at(-1)?.get('classification')).toBeNull()

    await chooseMode(user, '전술')
    expect(screen.getByRole('heading', { level: 1, name: '모든 퍼즐' })).toBeInTheDocument()
    await waitFor(() => expect(requests.at(-1)?.get('mode')).toBeNull())
    expect(within(screen.getByRole('navigation', { name: '퍼즐 분류' })).getByRole('button', { name: /^포크/ })).toBeInTheDocument()
  })

  it('최선수를 두면 정답 — 결과에는 정답 한 줄(수 + 평가)·경기 보러 가기·최선 수순·버튼 3개만 두고 SOLVED 로 기록한다', async () => {
    const requests = mockPuzzles(byMode())
    const user = userEvent.setup()
    const panel = await openMistakePuzzle(user)

    await user.click(within(panel).getByRole('button', { name: '힌트' }))
    drop('e6', 'f5')

    const result = await screen.findByLabelText('퍼즐 결과')
    // 머리는 정답만 (힌트 사용·테마·설명 없음)
    expect(within(result).getByRole('status')).toHaveTextContent(/^정답$/)
    expect(boardMarker()).toBe('good:f5')
    const answer = within(result).getByRole('region', { name: '정답' })
    expect(answer).toHaveTextContent(/^정답28\.\.\.Kf5−6\.3경기 보러 가기$/)
    expect(within(answer).getByRole('link', { name: '경기 보러 가기' })).toHaveAttribute(
      'href',
      '/games/351049825678000200?move=54&line=e6f5,f1e2,f5e4,e5c7,b4e7',
    )
    // 기보: 게임 수순 + 최선수부터 엔진 수순, 지금 칸은 최선수
    const moves = within(result).getByLabelText('기보')
    expect(moves).toHaveTextContent(/28\.Be5Kf529\.Ke2Ke430\.Bc7Be7$/)
    expect(within(moves).getByRole('button', { name: 'Kf5' })).toHaveAttribute('data-current', 'true')
    expect(within(result).queryByRole('region', { name: '내 실전과 비교' })).not.toBeInTheDocument()
    expect(result).not.toHaveTextContent(/전술 테마|정답 수순|실전에서|힌트 사용/)
    expect(within(panel).getByRole('button', { name: /다시 풀기/ })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: '분석' })).toBeInTheDocument()
    expect(within(panel).getByRole('button', { name: /다음 퍼즐/ })).toBeInTheDocument()

    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0]).toMatchObject({ puzzleId: '21', body: { outcome: 'SOLVED', hintUsed: true } })

    // 기보의 다음 수를 눌러 엔진 수순을 본다
    await user.click(within(moves).getByRole('button', { name: 'Ke2' }))
    expect(screen.getByTestId('chessboard').getAttribute('data-position')).toMatch(/^8\/1p3p2\/p7\/3pBk2\/1b1P2p1\/6P1\/PP2KP2\/8 b/)
  })

  it('최선은 아니지만 괜찮은 수는 실패가 아니다 — 「더 좋은 수가 있습니다」와 흰 ✓ 뒤 되돌리고, 그 뒤 최선수를 찾으면 SOLVED', async () => {
    const requests = mockPuzzles(byMode())
    const user = userEvent.setup()
    const panel = await openMistakePuzzle(user)

    drop('f7', 'f6')

    expect(boardMarker()).toBe('decent:f6')
    expect(within(panel).getByRole('status')).toHaveTextContent(/^더 좋은 수가 있습니다$/)
    expect(within(panel).getByLabelText('기보')).toHaveTextContent(/28\.Be5f6$/)

    // 시작 장면으로 되돌린다. 한 줄은 다음 수를 둘 때까지 남는다
    await waitFor(() => expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', MISTAKE_FEN), { timeout: 2000 })
    expect(boardMarker()).toBeNull()
    expect(within(panel).getByLabelText('기보')).toHaveTextContent(/28\.Be5…$/)
    expect(within(panel).getByRole('status')).toHaveTextContent(/^더 좋은 수가 있습니다$/)
    expect(requests.attempts).toHaveLength(0)

    drop('e6', 'f5')

    const result = await screen.findByLabelText('퍼즐 결과')
    expect(within(result).getByRole('status')).toHaveTextContent(/^정답$/)
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0].body).toEqual({ outcome: 'SOLVED', hintUsed: false })
  })

  it('실전에서 둔 그 수를 두면 실패 — 칸 위와 기보에 그 수의 기호(?)만 보이고 FAILED 로 기록한다', async () => {
    const requests = mockPuzzles(byMode())
    const user = userEvent.setup()
    const panel = await openMistakePuzzle(user)

    drop('b4', 'd6')

    expect(boardMarker()).toBe('mistake:d6')
    expect(within(panel).getByRole('status')).toHaveTextContent(/^실패$/)
    expect(within(panel).getByLabelText('기보')).toHaveTextContent(/28\.Be5Bd6\?$/)
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0].body).toEqual({ outcome: 'FAILED', hintUsed: false })
  })

  it('실전 수가 블런더였으면 칸 위에 ??', async () => {
    mockPuzzles(byMode(createMistakePuzzle({ playedClassification: 'blunder' })))
    const user = userEvent.setup()
    const panel = await openMistakePuzzle(user)

    drop('b4', 'd6')

    expect(boardMarker()).toBe('blunder:d6')
    // 복기 보드와 같은 배지를 도착 칸(흑 시점 d6)에 붙인다
    const badge = screen.getByTestId('move-feedback')
    expect(badge).toHaveTextContent('??')
    expect(badge).toHaveAttribute('data-square', 'd6')
    expect(within(panel).getByLabelText('기보')).toHaveTextContent(/28\.Be5Bd6\?\?$/)
  })

  it('실전에서 퀸으로 프로모션한 장면에서 다른 기물을 고르면 「실전에서 둔 그 수」가 아니라 그냥 틀린 수다', async () => {
    const fen = '8/P7/8/8/8/8/8/k5K1 w - - 0 1'
    mockPuzzles(
      byMode(
        createMistakePuzzle({ fen, color: 'WHITE', lastMove: 'a2a1', solution: ['a7a8r'], bestLine: ['a7a8r'], goodMoves: [], playedSan: 'a8=Q+' }),
      ),
    )
    const user = userEvent.setup()
    await openMistakePuzzle(user, fen)

    drop('a7', 'a8')
    await user.click(screen.getByRole('button', { name: '비숍' }))
    expect(boardMarker()).toBe('bad:a8')

    await waitFor(() => expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', fen), { timeout: 3000 })
    drop('a7', 'a8')
    await user.click(screen.getByRole('button', { name: '퀸' }))
    expect(boardMarker()).toBe('mistake:a8')
  })

  it('그 밖의 수는 실패 — 칸 위에 ✗, 되돌린 뒤 최선수를 찾아도 결과는 실패이고 기록은 한 번', async () => {
    const requests = mockPuzzles(byMode())
    const user = userEvent.setup()
    const panel = await openMistakePuzzle(user)

    drop('e6', 'd7')

    expect(boardMarker()).toBe('bad:d7')
    expect(within(panel).getByRole('status')).toHaveTextContent(/^실패$/)
    expect(within(panel).getByLabelText('기보')).toHaveTextContent(/28\.Be5Kd7$/)

    await waitFor(() => expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', MISTAKE_FEN))
    expect(within(panel).getByRole('status')).toHaveTextContent(/^실패$/)

    drop('e6', 'f5')

    const result = await screen.findByLabelText('퍼즐 결과')
    expect(within(result).getByRole('status')).toHaveTextContent(/^실패$/)
    expect(within(result).getByRole('region', { name: '정답' })).toHaveTextContent('28...Kf5')
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0].body).toEqual({ outcome: 'FAILED', hintUsed: false })
  })

  it('정답 보기는 최선수를 보여주고 REVEALED — 분석은 퍼즐 시작 장면부터 최선 수순으로', async () => {
    const requests = mockPuzzles(byMode())
    const user = userEvent.setup()
    const panel = await openMistakePuzzle(user)

    await user.click(within(panel).getByRole('button', { name: '정답 보기' }))

    const result = await screen.findByLabelText('퍼즐 결과', {}, { timeout: 4000 })
    expect(within(result).getByRole('status')).toHaveTextContent(/^실패$/)
    expect(within(result).getByRole('region', { name: '정답' })).toHaveTextContent('28...Kf5−6.3')
    expect(boardMarker()).toBeNull()
    await waitFor(() => expect(requests.attempts).toHaveLength(1))
    expect(requests.attempts[0].body).toEqual({ outcome: 'REVEALED', hintUsed: false })

    await user.click(screen.getByRole('button', { name: '분석' }))

    const analysis = screen.getByRole('complementary', { name: '퍼즐 분석 패널' })
    const moves = within(analysis).getByLabelText('분석 기보')
    expect(moves).toHaveTextContent(/Be5.*Kf5.*Ke2.*Ke4.*Bc7.*Be7/)
    expect(moves).not.toHaveTextContent('?')
    expect(within(analysis).getByRole('link', { name: '경기 보러 가기' })).toHaveAttribute(
      'href',
      '/games/351049825678000200?move=54&line=e6f5,f1e2,f5e4,e5c7,b4e7',
    )
  })

  it('내 실수 퍼즐이 하나도 없으면 게임 분석을 안내하고, 메뉴에는 「모든 실수」만 둔다', async () => {
    mockPuzzles(
      (params) => (params.get('mode') === 'MISTAKE' ? { puzzle: null, totalCount: 0 } : { puzzle: createPuzzle(), totalCount: 2 }),
      undefined,
      createMistakeCounts(),
    )
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)
    await screen.findByRole('complementary', { name: '퍼즐 패널' })

    await chooseMode(user, '내 실수')

    expect(await screen.findByText('아직 내 실수 퍼즐이 없습니다.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '내 게임 보러 가기' })).toHaveAttribute('href', '/games')
    const nav = screen.getByRole('navigation', { name: '퍼즐 분류' })
    await waitFor(() => expect(within(nav).getByRole('button', { name: /^모든 실수/ })).toHaveTextContent('모든 실수0'))
    expect(within(nav).getAllByRole('button')).toHaveLength(1)
    expect(within(nav).queryByRole('switch')).not.toBeInTheDocument()
  })

  it('내 실수를 다 풀었으면 안내하고, 「푼 퍼즐 다시 풀기」로 푼 내 실수도 받는다', async () => {
    const requests = mockPuzzles(
      (params) =>
        params.get('mode') !== 'MISTAKE'
          ? { puzzle: createPuzzle(), totalCount: 2 }
          : params.get('includeSolved') === 'true'
            ? { puzzle: createMistakePuzzle(), totalCount: 3, remainingCount: 0 }
            : { puzzle: null, totalCount: 3, remainingCount: 0 },
      undefined,
      createMistakeCounts({ blunder: [1, 0], mistake: [2, 0] }, { ENDGAME: [3, 0] }),
    )
    const user = userEvent.setup()
    renderWithProviders(<PuzzlePage />)
    await screen.findByRole('complementary', { name: '퍼즐 패널' })

    await chooseMode(user, '내 실수')

    expect(await screen.findByText('내 실수를 모두 풀었습니다.')).toBeInTheDocument()
    const nav = screen.getByRole('navigation', { name: '퍼즐 분류' })
    await waitFor(() => expect(within(nav).getByRole('button', { name: /^블런더/ })).toHaveTextContent('모두 풀었습니다'))

    await user.click(screen.getByRole('button', { name: '푼 퍼즐 다시 풀기' }))

    await waitFor(() => expect(screen.getByTestId('chessboard')).toHaveAttribute('data-position', MISTAKE_FEN))
    expect(requests.at(-1)?.get('mode')).toBe('MISTAKE')
    expect(requests.at(-1)?.get('includeSolved')).toBe('true')
    expect(screen.queryByText('푼 퍼즐도 함께 나옵니다.')).not.toBeInTheDocument()
  })
})
