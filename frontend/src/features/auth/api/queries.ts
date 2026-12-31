import { useQuery } from '@tanstack/react-query'
import { fetchMe } from './authApi'
import { authKeys } from './queryKeys'

/**
 * 로그인 상태. data가 null이면 로그인하지 않은 것이고, undefined면 아직 모르는 것이다.
 * 한 번 읽으면 다시 묻지 않는다. 쓰는 중에 로그인이 끝나면 app/queryClient.ts가 null로 바꾼다.
 */
export function useMe() {
  return useQuery({
    queryKey: authKeys.me(),
    queryFn: fetchMe,
    staleTime: Infinity,
  })
}
