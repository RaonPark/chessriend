import { useMutation } from '@tanstack/react-query'
import { leaveTo } from '../utils/leaveTo'
import { logout } from './authApi'

/** 로그아웃하고 첫 화면을 새로 연다 — 메모리에 남은 게임·퍼즐 데이터가 함께 사라진다 */
export function useLogout() {
  return useMutation({
    mutationFn: logout,
    onSuccess: () => leaveTo('/'),
  })
}
