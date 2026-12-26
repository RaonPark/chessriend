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

function post<T>(path: string, body: object): Promise<T> {
  return apiFetch<T>(path, { method: 'POST', body: JSON.stringify(body) })
}

export interface Credentials {
  email: string
  password: string
}

export function login(credentials: Credentials): Promise<void> {
  return post('/api/auth/login', credentials)
}

export interface SignupStarted {
  /** 코드를 확인할 때 함께 보낸다. 이 브라우저만 안다 */
  signupId: string
  resendAfterSeconds: number
}

export function startSignup(credentials: Credentials): Promise<SignupStarted> {
  return post('/api/auth/signup', credentials)
}

export function resendSignupCode(signupId: string): Promise<Pick<SignupStarted, 'resendAfterSeconds'>> {
  return post('/api/auth/signup/resend', { signupId })
}

export function verifySignup(params: { signupId: string; code: string }): Promise<void> {
  return post('/api/auth/signup/verify', params)
}

/** 가입되지 않은 이메일이어도 성공한다 (가입 여부를 알려 주지 않는다) */
export function requestPasswordReset(email: string): Promise<void> {
  return post('/api/auth/password-reset', { email })
}

export function confirmPasswordReset(params: { token: string; password: string }): Promise<void> {
  return post('/api/auth/password-reset/confirm', params)
}
