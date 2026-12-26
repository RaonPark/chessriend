import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { apiFetch, ApiError, ensureSession } from '../apiClient'

describe('apiFetch', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('성공 응답을 JSON으로 파싱한다', async () => {
    const mockData = { id: '1', name: 'test' }
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify(mockData), { status: 200 }),
    )

    const result = await apiFetch('/api/test')
    expect(result).toEqual(mockData)
  })

  it('Content-Type 헤더를 자동 설정한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({}), { status: 200 }),
    )

    await apiFetch('/api/test')

    expect(fetch).toHaveBeenCalledWith(
      '/api/test',
      expect.objectContaining({
        headers: expect.objectContaining({
          'Content-Type': 'application/json',
        }),
      }),
    )
  })

  it('커스텀 헤더를 병합한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({}), { status: 200 }),
    )

    await apiFetch('/api/test', {
      headers: { Authorization: 'Bearer token' },
    })

    expect(fetch).toHaveBeenCalledWith(
      '/api/test',
      expect.objectContaining({
        headers: expect.objectContaining({
          'Content-Type': 'application/json',
          Authorization: 'Bearer token',
        }),
      }),
    )
  })

  it('429면 Retry-After를 초로 읽고, 없으면 비워 둔다', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response('{}', { status: 429, headers: { 'Retry-After': '600' } }))
      .mockResolvedValueOnce(new Response('{}', { status: 500 }))

    await expect(apiFetch('/api/test')).rejects.toMatchObject({ status: 429, retryAfterSeconds: 600 })
    await expect(apiFetch('/api/test')).rejects.toMatchObject({ status: 500, retryAfterSeconds: undefined })
  })

  it('로그인 API의 401은 비밀번호가 틀린 것이라 재발급하거나 다시 보내지 않는다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('{}', { status: 401 }))

    await expect(apiFetch('/api/auth/login', { method: 'POST' })).rejects.toMatchObject({ status: 401 })

    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('에러 응답을 ApiError로 변환한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ message: 'Not Found' }), { status: 404 }),
    )

    try {
      await apiFetch('/api/test')
      expect.unreachable('should have thrown')
    } catch (e) {
      expect(e).toBeInstanceOf(ApiError)
      expect((e as ApiError).status).toBe(404)
      expect((e as ApiError).message).toBe('Not Found')
    }
  })

  it('에러 응답이 JSON이 아닐 때 statusText를 사용한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response('Server Error', { status: 500, statusText: 'Internal Server Error' }),
    )

    await expect(apiFetch('/api/test')).rejects.toMatchObject({
      status: 500,
      message: 'Internal Server Error',
    })
  })

  it('RequestInit 옵션을 전달한다', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({}), { status: 200 }),
    )

    await apiFetch('/api/test', { method: 'POST', body: '{}' })

    expect(fetch).toHaveBeenCalledWith(
      '/api/test',
      expect.objectContaining({ method: 'POST', body: '{}' }),
    )
  })
})

describe('CSRF 토큰', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(null, { status: 204 }))
    document.cookie = 'other=1'
    document.cookie = 'XSRF-TOKEN=token-1'
  })
  afterEach(() => {
    document.cookie = 'XSRF-TOKEN=; max-age=0'
  })

  const sentHeaders = () => vi.mocked(fetch).mock.calls[0][1]?.headers

  it.each(['POST', 'PUT', 'PATCH', 'DELETE'])('%s 요청에 쿠키 값을 헤더로 보낸다', async (method) => {
    await apiFetch('/api/test', { method })
    expect(sentHeaders()).toMatchObject({ 'X-XSRF-TOKEN': 'token-1' })
  })

  it('GET 요청에는 붙이지 않는다', async () => {
    await apiFetch('/api/test')
    expect(sentHeaders()).not.toHaveProperty('X-XSRF-TOKEN')
  })

  it('쿠키가 없으면 붙이지 않는다', async () => {
    document.cookie = 'XSRF-TOKEN=; max-age=0'
    await apiFetch('/api/test', { method: 'POST' })
    expect(sentHeaders()).not.toHaveProperty('X-XSRF-TOKEN')
  })
})

describe('로그인 이어 가기', () => {
  /** 재발급이 성공하기 전까지 401을 주는 서버. 보낸 요청을 순서대로 남긴다 */
  function mockServer({ refreshStatus }: { refreshStatus: number }) {
    const requests: string[] = []
    let alive = false
    vi.restoreAllMocks()
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      requests.push(`${init?.method ?? 'GET'} ${String(input)}`)
      if (input === '/api/auth/refresh') {
        alive = refreshStatus === 204
        return new Response(refreshStatus === 204 ? null : '{"message":"refresh failed"}', { status: refreshStatus })
      }
      return alive ? new Response(init?.body ?? '{"ok":true}', { status: 200 }) : new Response('{"message":"Login required"}', { status: 401 })
    })
    return requests
  }

  it('401이면 재발급하고 같은 요청을 다시 보낸다', async () => {
    const requests = mockServer({ refreshStatus: 204 })

    await expect(apiFetch('/api/folders', { method: 'POST', body: '{"name":"연구"}' })).resolves.toEqual({ name: '연구' })

    expect(requests).toEqual(['POST /api/folders', 'POST /api/auth/refresh', 'POST /api/folders'])
  })

  it('여러 요청이 함께 401을 받아도 재발급은 한 번만 한다', async () => {
    const requests = mockServer({ refreshStatus: 204 })

    await Promise.all([apiFetch('/api/a'), apiFetch('/api/b'), apiFetch('/api/c')])

    expect(requests.filter((r) => r === 'POST /api/auth/refresh')).toHaveLength(1)
  })

  it('로그인이 끝났으면 다시 보내지 않고 401을 던진다. 다음 요청은 재발급을 새로 해 본다', async () => {
    const requests = mockServer({ refreshStatus: 401 })

    await expect(apiFetch('/api/a')).rejects.toMatchObject({ status: 401, message: 'Login required' })
    expect(requests).toEqual(['GET /api/a', 'POST /api/auth/refresh'])

    await expect(apiFetch('/api/a')).rejects.toMatchObject({ status: 401 })
    expect(requests).toHaveLength(4)
  })

  it('재발급이 서버 오류면 로그아웃(401)이 아니라 그 오류를 던진다', async () => {
    mockServer({ refreshStatus: 503 })
    await expect(apiFetch('/api/a')).rejects.toMatchObject({ status: 503 })
  })

  it('ensureSession은 로그인이 살아 있으면 끝나고, 끝났으면 401을 던진다', async () => {
    mockServer({ refreshStatus: 204 })
    await expect(ensureSession()).resolves.toBeUndefined()
    mockServer({ refreshStatus: 401 })
    await expect(ensureSession()).rejects.toMatchObject({ status: 401 })
  })
})

describe('ApiError', () => {
  it('status와 message를 가진다', () => {
    const error = new ApiError(404, 'Not Found')
    expect(error.status).toBe(404)
    expect(error.message).toBe('Not Found')
    expect(error.name).toBe('ApiError')
    expect(error).toBeInstanceOf(Error)
  })
})
