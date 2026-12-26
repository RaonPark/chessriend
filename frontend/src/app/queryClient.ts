import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query'
import { authKeys } from '@/features/auth'
import { isUnauthorized } from '@/shared/api/apiClient'

export function createAppQueryClient(): QueryClient {
  // 쓰는 중에 로그인이 끝나면(만료·다른 탭에서 로그아웃) 어느 요청이 먼저 알아채든 로그인 페이지로 가게 한다
  const onError = (error: Error) => {
    if (isUnauthorized(error)) queryClient.setQueryData(authKeys.me(), null)
  }
  const queryClient = new QueryClient({
    queryCache: new QueryCache({ onError }),
    mutationCache: new MutationCache({ onError }),
    defaultOptions: {
      queries: {
        staleTime: 1000 * 60 * 5, // 5분
        // 401은 apiFetch가 이미 재발급까지 해 본 결과라 다시 해도 같다
        retry: (failureCount, error) => failureCount < 1 && !isUnauthorized(error),
      },
    },
  })
  return queryClient
}
