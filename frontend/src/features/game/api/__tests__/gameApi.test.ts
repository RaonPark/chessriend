import { describe, it, expect, vi, beforeEach } from 'vitest'
import { fetchGames, fetchGame, deleteGame, deleteGames, deleteAllGames, submitAnalysis, updateAnnotations, createImportEventSource, fetchOpeningSummary } from '../gameApi'
import { ApiError } from '@/shared/api/apiClient'
import type { GameAnalysis } from '../../types/game'

describe('fetchGames', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('필터 없이 /api/games를 호출한다', async () => {
    const mockData = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0, hasNext: false, hasPrevious: false }
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify(mockData), { status: 200 }),
    )

    const result = await fetchGames()
    expect(result).toEqual(mockData)
    expect(fetch).toHaveBeenCalledWith('/api/games', expect.anything())
  })

  it('결과·레이팅 필터를 쿼리스트링으로 변환한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ content: [] }), { status: 200 }),
    )

    await fetchGames({ outcome: 'LOSS', ratingBand: 'UNRATED' })

    const calledUrl = (fetch as ReturnType<typeof vi.fn>).mock.calls[0][0] as string
    expect(calledUrl).toContain('outcome=LOSS')
    expect(calledUrl).toContain('ratingBand=UNRATED')
  })

  it('필터를 쿼리스트링으로 변환한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ content: [] }), { status: 200 }),
    )

    await fetchGames({ page: 1, size: 10, source: 'LICHESS', timeCategories: ['BLITZ'] })

    const calledUrl = (fetch as ReturnType<typeof vi.fn>).mock.calls[0][0] as string
    expect(calledUrl).toContain('page=1')
    expect(calledUrl).toContain('size=10')
    expect(calledUrl).toContain('source=LICHESS')
    expect(calledUrl).toContain('timeCategory=BLITZ')
  })

  it('시간 분류 여러 개는 같은 이름으로 반복하고, 분석한 게임만은 analyzed=true', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(JSON.stringify({ content: [] }), { status: 200 }))

    await fetchGames({ timeCategories: ['BULLET', 'ULTRABULLET'], analyzed: true })
    await fetchGames({ timeCategories: [], analyzed: false })

    const params = (i: number) => new URL((fetch as ReturnType<typeof vi.fn>).mock.calls[i][0] as string, 'http://localhost').searchParams
    expect(params(0).getAll('timeCategory')).toEqual(['BULLET', 'ULTRABULLET'])
    expect(params(0).get('analyzed')).toBe('true')
    expect(params(1).has('timeCategory')).toBe(false)
    expect(params(1).has('analyzed')).toBe(false)
  })

  it('오프닝 머리판은 고른 오프닝만 보낸다', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(JSON.stringify({ family: 'Italian Game', wins: 0, draws: 0, losses: 0, analyzedCount: 0 }), { status: 200 }))

    await fetchOpeningSummary({ openingFamily: 'Italian Game', openingVariation: 'Two Knights Defense' })
    await fetchOpeningSummary({ openingFamily: 'Sicilian Defense', openingBase: true })

    const url = (i: number) => new URL((fetch as ReturnType<typeof vi.fn>).mock.calls[i][0] as string, 'http://localhost')
    expect(url(0).pathname).toBe('/api/games/openings/summary')
    expect(url(0).searchParams.get('openingVariation')).toBe('Two Knights Defense')
    expect(url(0).searchParams.has('openingBase')).toBe(false)
    expect(url(1).searchParams.get('openingBase')).toBe('true')
  })

  it('오프닝 패밀리·바리에이션·기본형을 쿼리스트링으로 변환한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(JSON.stringify({ content: [] }), { status: 200 }))
    const calledParams = (i: number) =>
      new URL((fetch as ReturnType<typeof vi.fn>).mock.calls[i][0] as string, 'http://localhost').searchParams

    await fetchGames({ openingFamily: 'Italian Game', openingVariation: 'Two Knights Defense' })
    await fetchGames({ openingFamily: 'Sicilian Defense', openingBase: true })
    await fetchGames({ openingFamily: "King's Pawn Game", openingBase: false })

    expect(calledParams(0).get('openingFamily')).toBe('Italian Game')
    expect(calledParams(0).get('openingVariation')).toBe('Two Knights Defense')
    expect(calledParams(0).has('openingBase')).toBe(false)
    expect(calledParams(1).get('openingBase')).toBe('true')
    expect(calledParams(1).has('openingVariation')).toBe(false)
    // false 는 보내지 않는다 (백엔드 기본값 false)
    expect(calledParams(2).get('openingFamily')).toBe("King's Pawn Game")
    expect(calledParams(2).has('openingBase')).toBe(false)
  })

  it('undefined 필터는 쿼리스트링에 포함하지 않는다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ content: [] }), { status: 200 }),
    )

    await fetchGames({ page: 0 })

    const calledUrl = (fetch as ReturnType<typeof vi.fn>).mock.calls[0][0] as string
    expect(calledUrl).toContain('page=0')
    expect(calledUrl).not.toContain('source')
    expect(calledUrl).not.toContain('timeCategory')
  })
})

describe('fetchGame', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('ID로 단건 조회한다', async () => {
    const game = { id: '42', source: 'LICHESS' }
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify(game), { status: 200 }),
    )

    const result = await fetchGame('42')
    expect(result).toEqual(game)

    const calledUrl = (fetch as ReturnType<typeof vi.fn>).mock.calls[0][0] as string
    expect(calledUrl).toContain('/api/games/42')
  })
})

describe('deleteGame', () => {
  it('DELETE /api/games/:id를 호출한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(null, { status: 204 }),
    )

    await deleteGame('42')

    expect(fetch).toHaveBeenCalledWith('/api/games/42', { method: 'DELETE' })
  })

  it('실패 시 ApiError를 던진다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ message: 'Game not found' }), { status: 404 }),
    )

    await expect(deleteGame('999')).rejects.toThrow(ApiError)
  })
})

describe('deleteGames', () => {
  it('DELETE /api/games/batch를 호출하며 ids를 body로 전송한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(null, { status: 204 }),
    )

    await deleteGames(['1', '2', '3'])

    expect(fetch).toHaveBeenCalledWith('/api/games/batch', {
      method: 'DELETE',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(['1', '2', '3']),
    })
  })
})

describe('deleteAllGames', () => {
  it('DELETE /api/games/all을 호출한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(null, { status: 204 }),
    )

    await deleteAllGames()

    expect(fetch).toHaveBeenCalledWith('/api/games/all', { method: 'DELETE' })
  })
})

describe('updateAnnotations', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('PUT /api/games/:id/annotations를 호출한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(null, { status: 204, headers: { 'content-length': '0' } }),
    )

    const annotations = {
      moveComments: { '0': '좋은 수' },
      variations: [{ startMoveIndex: 1, moves: ['d6'], comment: '', moveComments: {} }],
      moveArrows: { '0': [{ startSquare: 'g1', endSquare: 'f3', color: '#ffaa00' }] },
      interestingMoves: [0],
    }

    await updateAnnotations('42', annotations)

    const [url, init] = (fetch as ReturnType<typeof vi.fn>).mock.calls[0]
    expect(url).toContain('/api/games/42/annotations')
    expect(init.method).toBe('PUT')
    expect(JSON.parse(init.body)).toEqual(annotations)
  })

  it('실패 시 ApiError를 던진다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ message: 'Game not found' }), { status: 404 }),
    )

    await expect(updateAnnotations('999', { moveComments: {}, variations: [], moveArrows: {}, interestingMoves: [] })).rejects.toThrow(ApiError)
  })
})

describe('submitAnalysis', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  const sampleAnalysis: GameAnalysis = {
    evaluations: [
      { moveIndex: 0, evalBefore: { cp: 20, mate: null }, evalAfter: { cp: 15, mate: null }, cpLoss: 5, classification: null },
    ],
    depth: 16,
    analyzedAt: '2026-05-30T00:00:00.000Z',
  }

  it('POST /api/games/:id/analysis를 호출하며 analysis를 body로 전송한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify(sampleAnalysis), { status: 200 }),
    )

    const result = await submitAnalysis('42', sampleAnalysis)
    expect(result).toEqual(sampleAnalysis)

    const [url, init] = (fetch as ReturnType<typeof vi.fn>).mock.calls[0]
    expect(url).toContain('/api/games/42/analysis')
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body)).toEqual(sampleAnalysis)
  })

  it('실패 시 ApiError를 던진다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ message: 'Game not found' }), { status: 404 }),
    )

    await expect(submitAnalysis('999', sampleAnalysis)).rejects.toThrow(ApiError)
  })
})

describe('createImportEventSource', () => {
  it('올바른 URL로 EventSource를 생성한다', () => {
    const MockEventSource = vi.fn()
    vi.stubGlobal('EventSource', MockEventSource)

    createImportEventSource({
      source: 'LICHESS',
      username: 'testuser',
      max: 50,
    })

    const calledUrl = MockEventSource.mock.calls[0][0] as string
    expect(calledUrl).toContain('source=LICHESS')
    expect(calledUrl).toContain('username=testuser')
    expect(calledUrl).toContain('max=50')

    vi.unstubAllGlobals()
  })

  it('선택적 파라미터를 포함한다', () => {
    const MockEventSource = vi.fn()
    vi.stubGlobal('EventSource', MockEventSource)

    createImportEventSource({
      source: 'CHESS_COM',
      username: 'player',
      since: '2024-01-01T00:00:00Z',
      until: '2024-12-31T23:59:59Z',
      timeCategory: 'BLITZ',
      rated: true,
    })

    const calledUrl = MockEventSource.mock.calls[0][0] as string
    expect(calledUrl).toContain('source=CHESS_COM')
    expect(calledUrl).toContain('username=player')
    expect(calledUrl).toContain('since=')
    expect(calledUrl).toContain('until=')
    expect(calledUrl).toContain('timeCategory=BLITZ')
    expect(calledUrl).toContain('rated=true')

    vi.unstubAllGlobals()
  })

  it('undefined 파라미터는 쿼리스트링에 포함하지 않는다', () => {
    const MockEventSource = vi.fn()
    vi.stubGlobal('EventSource', MockEventSource)

    createImportEventSource({
      source: 'LICHESS',
      username: 'testuser',
    })

    const calledUrl = MockEventSource.mock.calls[0][0] as string
    expect(calledUrl).not.toContain('max=')
    expect(calledUrl).not.toContain('since=')
    expect(calledUrl).not.toContain('until=')
    expect(calledUrl).not.toContain('timeCategory=')
    expect(calledUrl).not.toContain('rated=')

    vi.unstubAllGlobals()
  })
})
