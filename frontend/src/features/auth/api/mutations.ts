import { useMutation, useQueryClient } from '@tanstack/react-query'
import { leaveTo } from '../utils/leaveTo'
import {
  confirmPasswordReset,
  login,
  logout,
  requestPasswordReset,
  resendSignupCode,
  startSignup,
  verifySignup,
} from './authApi'
import { authKeys } from './queryKeys'

/** 로그아웃하고 첫 화면을 새로 연다 — 메모리에 남은 게임·퍼즐 데이터가 함께 사라진다 */
export function useLogout() {
  return useMutation({
    mutationFn: logout,
    onSuccess: () => leaveTo('/'),
  })
}

/** 로그인되면 내 정보를 다시 읽는다. 그러면 GuestOnly가 가려던 화면으로 보낸다 */
function useReloadMe() {
  const queryClient = useQueryClient()
  return () => queryClient.refetchQueries({ queryKey: authKeys.me() }, { throwOnError: true })
}

export function useLogin() {
  const reloadMe = useReloadMe()
  return useMutation({ mutationFn: login, onSuccess: reloadMe })
}

export function useStartSignup() {
  return useMutation({ mutationFn: startSignup })
}

export function useResendSignupCode() {
  return useMutation({ mutationFn: resendSignupCode })
}

/** 코드가 맞으면 가입이 끝나고 바로 로그인된다 */
export function useVerifySignup() {
  const reloadMe = useReloadMe()
  return useMutation({ mutationFn: verifySignup, onSuccess: reloadMe })
}

export function useRequestPasswordReset() {
  return useMutation({ mutationFn: requestPasswordReset })
}

/** 비밀번호를 바꾸면 서버가 이 브라우저까지 로그아웃시킨다 */
export function useConfirmPasswordReset() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: confirmPasswordReset,
    onSuccess: () => queryClient.setQueryData(authKeys.me(), null),
  })
}
