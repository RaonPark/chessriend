import { apiFetch } from '@/shared/api/apiClient'
import type { User } from '../types/user'

const ME = '/api/users/me'

export function changeNickname(nickname: string): Promise<User> {
  return apiFetch(ME, { method: 'PATCH', body: JSON.stringify({ nickname }) })
}

/** 다른 기기는 로그아웃되고, 이 브라우저는 새 로그인 쿠키를 받아 그대로 쓴다 */
export function changePassword(params: { currentPassword: string; newPassword: string }): Promise<void> {
  return apiFetch(`${ME}/password`, { method: 'POST', body: JSON.stringify(params) })
}
