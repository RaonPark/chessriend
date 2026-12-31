import { ApiError } from '@/shared/api/apiClient'

/** 가입 코드·재설정 링크를 더 쓸 수 없음 (만료·사용됨·횟수 초과) */
export function isGone(error: unknown): boolean {
  return error instanceof ApiError && error.status === 410
}

/** 가입하려는 이메일의 계정이 이미 있음 */
export function isAlreadyRegistered(error: unknown): boolean {
  return error instanceof ApiError && error.status === 409
}

export function loginErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 401) return '이메일 또는 비밀번호가 맞지 않습니다.'
  return tooMany(error, '로그인을 너무 많이 시도했습니다.') ?? '로그인에 실패했습니다. 다시 시도해 주세요.'
}

/** 가입 코드나 재설정 메일을 보내 달라고 했을 때 */
export function mailErrorMessage(error: unknown): string {
  return tooMany(error, '메일을 너무 많이 요청했습니다.') ?? '메일 발송에 실패했습니다. 다시 시도해 주세요.'
}

export function codeErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.status === 400) return '코드가 맞지 않습니다.'
  return tooMany(error, '코드를 너무 많이 틀렸습니다.') ?? '가입에 실패했습니다. 다시 시도해 주세요.'
}

/** 비밀번호를 바꾸려고 넣은 지금 비밀번호가 틀렸거나 막힌 것. 그 밖의 실패면 undefined */
export function passwordCheckError(error: unknown): string | undefined {
  if (error instanceof ApiError && error.status === 400) return '비밀번호가 맞지 않습니다.'
  return tooMany(error, '비밀번호를 너무 많이 틀렸습니다.')
}

/** 429면 언제 다시 할 수 있는지 올려 알린다 (한 시간부터는 시간으로) */
function tooMany(error: unknown, reason: string): string | undefined {
  if (!(error instanceof ApiError) || error.status !== 429) return undefined
  const minutes = Math.max(1, Math.ceil((error.retryAfterSeconds ?? 0) / 60))
  const wait = minutes < 60 ? `${minutes}분` : `${Math.ceil(minutes / 60)}시간`
  return `${reason} ${wait} 뒤에 다시 시도해 주세요.`
}
