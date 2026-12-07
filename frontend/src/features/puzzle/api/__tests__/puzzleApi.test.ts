import { describe, expect, it } from 'vitest'
import { http, HttpResponse } from 'msw'
import { server } from '@/test/mocks/server'
import { createPuzzle, createPuzzleThemeCounts } from '@/test/mocks/fixtures'
import { getVisitorId } from '@/shared/api/visitorId'
import { fetchPuzzleThemes, fetchRandomPuzzle, recordPuzzleAttempt } from '../puzzleApi'

describe('puzzleApi', () => {
  it('fetchRandomPuzzle 은 exclude·theme·includeSolved 가 있을 때만 쿼리에 넣고, 방문자 ID 헤더를 보낸다', async () => {
    const urls: string[] = []
    const visitorIds: (string | null)[] = []
    server.use(
      http.get('/api/puzzles/random', ({ request }) => {
        urls.push(new URL(request.url).search)
        visitorIds.push(request.headers.get('X-Visitor-Id'))
        return HttpResponse.json({ puzzle: createPuzzle(), totalCount: 1, remainingCount: 1 })
      }),
    )

    await fetchRandomPuzzle()
    await fetchRandomPuzzle({ exclude: '7', theme: 'FORK', includeSolved: false })
    await fetchRandomPuzzle({ includeSolved: true })

    expect(urls).toEqual(['', '?exclude=7&theme=FORK', '?includeSolved=true'])
    expect(visitorIds).toEqual([getVisitorId(), getVisitorId(), getVisitorId()])
  })

  it('fetchPuzzleThemes 는 방문자 기준 전체·안 푼·테마별 수를 받는다', async () => {
    const visitorIds: (string | null)[] = []
    server.use(
      http.get('/api/puzzles/themes', ({ request }) => {
        visitorIds.push(request.headers.get('X-Visitor-Id'))
        return HttpResponse.json(createPuzzleThemeCounts(3, { FORK: 2 }, { remainingCount: 1, remaining: { FORK: 1 } }))
      }),
    )

    const result = await fetchPuzzleThemes()

    expect(visitorIds).toEqual([getVisitorId()])
    expect(result.totalCount).toBe(3)
    expect(result.remainingCount).toBe(1)
    expect(result.themes.find((t) => t.theme === 'FORK')).toMatchObject({ count: 2, remaining: 1 })
  })

  it('recordPuzzleAttempt 는 결과를 JSON 으로 POST 하고 204 를 받는다', async () => {
    const received: { contentType: string | null; visitorId: string | null; body: unknown }[] = []
    server.use(
      http.post('/api/puzzles/:id/attempts', async ({ request, params }) => {
        expect(params.id).toBe('7')
        received.push({
          contentType: request.headers.get('Content-Type'),
          visitorId: request.headers.get('X-Visitor-Id'),
          body: await request.json(),
        })
        return new HttpResponse(null, { status: 204 })
      }),
    )

    await expect(recordPuzzleAttempt('7', { outcome: 'FAILED', hintUsed: true })).resolves.toBeUndefined()

    expect(received).toEqual([
      { contentType: 'application/json', visitorId: getVisitorId(), body: { outcome: 'FAILED', hintUsed: true } },
    ])
  })
})
