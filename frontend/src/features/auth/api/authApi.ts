import { apiFetch, isUnauthorized } from '@/shared/api/apiClient'
import type { User } from '../types/user'

/** 구글 로그인을 시작하는 주소. fetch가 아니라 링크로 연다 (서버가 구글로 넘긴다) */
export const GOOGLE_LOGIN_URL = '/api/auth/oauth2/authorization/google'

/** 로그인한 사용자. 로그인하지 않았으면 null */
export async function fetchMe(): Promise<User | null> {
  try {
    return await apiFetch<User>('/api/users/me')
  } catch (error) {
    if (isUnauthorized(error)) return null
    throw error
  }
}

export async function logout(): Promise<void> {
  await apiFetch('/api/auth/logout', { method: 'POST' })
}
