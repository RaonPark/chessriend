import { apiFetch } from '@/shared/api/apiClient'
import type { Account } from '../types/account'
import type { User } from '../types/user'

const ME = '/api/users/me'

function send<T>(method: 'POST' | 'PATCH', path: string, body: object): Promise<T> {
  return apiFetch<T>(path, { method, body: JSON.stringify(body) })
}

export function fetchAccount(): Promise<Account> {
  return apiFetch(`${ME}/account`)
}

export function changeNickname(nickname: string): Promise<User> {
  return send('PATCH', ME, { nickname })
}

/** 다른 기기는 로그아웃되고, 이 브라우저는 새 로그인 쿠키를 받아 그대로 쓴다 */
export function changePassword(params: { currentPassword: string; newPassword: string }): Promise<void> {
  return send('POST', `${ME}/password`, params)
}

/** 비밀번호가 맞으면 이동할 구글 주소를 준다. 결과는 `/account?google=` 로 돌아온다 */
export function startGoogleLink(password: string): Promise<{ authorizationUrl: string }> {
  return send('POST', `${ME}/google/link`, { password })
}

/** {@link changePassword} 처럼 다른 기기는 로그아웃된다 */
export function unlinkGoogle(password: string): Promise<void> {
  return send('POST', `${ME}/google/unlink`, { password })
}
