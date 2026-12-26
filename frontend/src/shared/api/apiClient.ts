const API_BASE = import.meta.env.VITE_API_BASE ?? ''

const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'
/** 로그인 자체를 다루는 API. 여기서 401은 비밀번호가 틀렸다는 뜻이라, 재발급하고 다시 보내면 틀린 횟수가 두 번 오른다 */
const AUTH_PATH = '/api/auth/'
/** 서버가 CSRF 토큰을 확인하지 않는 메서드 */
const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS', 'TRACE'])

export class ApiError extends Error {
  status: number
  /** 429일 때 다시 시도할 수 있을 때까지 남은 초 (`Retry-After`) */
  retryAfterSeconds?: number

  constructor(status: number, message: string, retryAfterSeconds?: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.retryAfterSeconds = retryAfterSeconds
  }
}

/** 로그인하지 않았거나 로그인이 끝남 (재발급까지 실패한 뒤) */
export function isUnauthorized(error: unknown): boolean {
  return error instanceof ApiError && error.status === 401
}

/**
 * 모든 API 호출이 지나는 곳. 서버를 바꾸는 요청에는 CSRF 토큰을 붙이고,
 * 액세스 토큰(15분)이 끝나 401을 받으면 재발급한 뒤 같은 요청을 한 번 더 보낸다.
 */
export async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  let res = await send(path, init)
  if (res.status === 401 && !path.startsWith(AUTH_PATH) && (await refreshSession())) res = await send(path, init)
  if (!res.ok) throw await toApiError(res)

  if (res.status === 204 || res.headers.get('content-length') === '0') {
    return undefined as T
  }

  return res.json()
}

/**
 * EventSource 를 열기 직전에 부른다. EventSource 는 401을 읽지 못해 재발급하고 다시 시도할 수 없으므로,
 * 먼저 일반 요청을 보내 액세스 토큰을 살려 둔다. 로그인이 끝났으면 401 {@link ApiError} 를 던진다.
 */
export async function ensureSession(): Promise<void> {
  await apiFetch('/api/users/me')
}

function send(path: string, init?: RequestInit): Promise<Response> {
  return fetch(`${API_BASE}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...csrfHeader(init?.method),
      ...init?.headers,
    },
  })
}

let refreshing: Promise<boolean> | null = null

/**
 * 액세스 토큰을 다시 받는다. 여러 요청이 함께 401을 받아도 재발급은 한 번만 보낸다.
 * 로그인이 끝났으면 false. 서버 오류는 로그아웃으로 착각하지 않게 그대로 던진다.
 */
function refreshSession(): Promise<boolean> {
  refreshing ??= send('/api/auth/refresh', { method: 'POST' })
    .then(async (res) => {
      if (res.ok) return true
      if (res.status === 401) return false
      throw await toApiError(res)
    })
    .finally(() => {
      refreshing = null
    })
  return refreshing
}

function csrfHeader(method = 'GET'): Record<string, string> {
  if (SAFE_METHODS.has(method.toUpperCase())) return {}
  const token = document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith(`${CSRF_COOKIE}=`))
    ?.slice(CSRF_COOKIE.length + 1)
  return token ? { [CSRF_HEADER]: token } : {}
}

async function toApiError(res: Response): Promise<ApiError> {
  const body = await res.json().catch(() => null)
  const retryAfter = Number(res.headers.get('Retry-After'))
  return new ApiError(res.status, body?.message ?? res.statusText, retryAfter > 0 ? retryAfter : undefined)
}
