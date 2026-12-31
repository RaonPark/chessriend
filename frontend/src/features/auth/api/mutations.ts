import { useMutation, useQueryClient } from '@tanstack/react-query'
import { leaveTo } from '../utils/leaveTo'
import { clearPendingSignup } from '../utils/pendingSignup'
import { changeNickname, changePassword, startGoogleLink, unlinkGoogle } from './accountApi'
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

/**
 * 로그인되면 내 정보를 다시 읽는다. 그러면 GuestOnly가 가려던 화면으로 보낸다.
 * 읽지 못해도 로그인은 끝났으므로 실패로 만들지 않고 페이지를 새로 연다
 */
function useReloadMe() {
  const queryClient = useQueryClient()
  return () =>
    queryClient.refetchQueries({ queryKey: authKeys.me() }, { throwOnError: true }).catch(() => leaveTo('/'))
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
  return useMutation({
    mutationFn: verifySignup,
    onSuccess: () => {
      clearPendingSignup() // 이미 쓴 코드라 남겨 두면 다음에 열었을 때 쓸 수 없는 코드 화면이 나온다
      return reloadMe()
    },
  })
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

export function useChangeNickname() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: changeNickname,
    onSuccess: (user) => queryClient.setQueryData(authKeys.me(), user),
  })
}

/** @param onChanged 보낸 뒤에 입력칸이 닫혀도 부른다 (`mutate` 에 넘기면 부르지 않는다) */
export function useChangePassword(onChanged: () => void) {
  return useMutation({ mutationFn: changePassword, onSuccess: onChanged })
}

export function useStartGoogleLink() {
  return useMutation({ mutationFn: startGoogleLink })
}

export function useUnlinkGoogle() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: unlinkGoogle,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: authKeys.account() }),
  })
}
