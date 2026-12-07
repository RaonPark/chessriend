/**
 * 방문자 ID — 로그인이 없어서 브라우저마다 익명 UUID 를 만들어 localStorage 에 둔다.
 * 푼 퍼즐처럼 "이 브라우저의 기록"을 서버가 나눌 때 요청 헤더로 보낸다. 인증이 아니다.
 */
export const VISITOR_ID_HEADER = 'X-Visitor-Id'

const STORAGE_KEY = 'chessriend-visitor-id'
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

/** localStorage 를 못 쓸 때(사생활 보호 모드 등) 이 탭에서만 유지할 ID */
let fallbackId: string | null = null

export function getVisitorId(): string {
  try {
    const saved = localStorage.getItem(STORAGE_KEY)
    if (saved && UUID_PATTERN.test(saved)) return saved
    const id = createUuid()
    localStorage.setItem(STORAGE_KEY, id)
    return id
  } catch {
    fallbackId ??= createUuid()
    return fallbackId
  }
}

/** 방문자 ID 헤더 — apiFetch 의 headers 에 넣는다 */
export function visitorHeaders(): Record<string, string> {
  return { [VISITOR_ID_HEADER]: getVisitorId() }
}

/** UUID v4. crypto.randomUUID 는 보안 컨텍스트(https·localhost)에서만 있어서 없으면 getRandomValues 로 만든다 */
export function createUuid(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40 // version 4
  bytes[8] = (bytes[8] & 0x3f) | 0x80 // variant 10xx
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}
