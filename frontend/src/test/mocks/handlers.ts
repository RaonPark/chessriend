import { http, HttpResponse } from 'msw'
import { createGameResponse, createPagedResponse, createUser, samplePatchNotes } from './fixtures'

const sampleGames = [
  createGameResponse({ id: '100', white: { name: 'testuser', rating: 1500 }, black: { name: 'magnus', rating: 2800 }, result: '0-1' }),
  createGameResponse({ id: '101', white: { name: 'hikaru', rating: 2700 }, black: { name: 'testuser', rating: 1500 }, result: '0-1' }),
  createGameResponse({ id: '102', result: '1/2-1/2' }),
]

export const handlers = [
  // 기본: 로그인한 상태. 로그인하지 않은 테스트는 server.use(...loggedOutHandlers)
  http.get('/api/users/me', () => HttpResponse.json(createUser())),

  http.get('/api/games', () => {
    return HttpResponse.json(createPagedResponse(sampleGames, { totalElements: 3 }))
  }),

  // 가져오기 상태 — 기본: 가져온 게임 없음, 쿨다운 없음
  http.get('/api/games/import/status', () =>
    HttpResponse.json({ latestGameAt: null, cooldownRemainingSeconds: 0 }),
  ),

  // 게임 분석 상태 — 기본: 바로 시작할 수 있음
  http.get('/api/games/:id/analysis/run/status', () =>
    HttpResponse.json({ blockedBy: null }),
  ),

  // :id보다 먼저 — "openings"가 게임 ID로 잡히지 않게
  http.get('/api/games/openings', () => HttpResponse.json([])),
  http.get('/api/folders', () => HttpResponse.json([])),
  http.get('/api/games/:id', ({ params }) => {
    const game = sampleGames.find((g) => g.id === params.id)
    if (!game) {
      return HttpResponse.json(
        { status: 404, error: 'Not Found', message: 'Game not found', timestamp: new Date().toISOString() },
        { status: 404 },
      )
    }
    return HttpResponse.json(game)
  }),

  http.delete('/api/games/all', () => {
    return new HttpResponse(null, { status: 204 })
  }),

  http.delete('/api/games/batch', () => {
    return new HttpResponse(null, { status: 204 })
  }),

  http.delete('/api/games/:id', () => {
    return new HttpResponse(null, { status: 204 })
  }),

  // 상단 메뉴 N 표시·꼬리말 버전 때문에 Layout 을 그리는 모든 테스트가 목록을 부른다
  http.get('/api/patch-notes', () => HttpResponse.json(samplePatchNotes)),
  http.get('/api/patch-notes/:version', ({ params }) => {
    const note = samplePatchNotes.find((n) => n.version === params.version)
    if (!note) {
      return HttpResponse.json(
        { status: 404, error: 'Not Found', message: 'Patch note not found', timestamp: new Date().toISOString() },
        { status: 404 },
      )
    }
    return HttpResponse.json({ ...note, content: `## ⚖️ 주요 변경 사항\n\n- ${note.title} 본문` })
  }),
]

const unauthorized = () =>
  HttpResponse.json(
    { status: 401, error: 'Unauthorized', message: 'Login required', timestamp: new Date().toISOString() },
    { status: 401 },
  )

/** 로그인하지 않은 상태 — 내 정보도 재발급도 401 */
export const loggedOutHandlers = [
  http.get('/api/users/me', unauthorized),
  http.post('/api/auth/refresh', unauthorized),
]
