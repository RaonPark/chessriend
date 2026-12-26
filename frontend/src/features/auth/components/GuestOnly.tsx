import type { ReactNode } from 'react'
import { Navigate } from 'react-router-dom'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { useMe } from '../api/queries'
import { peekReturnTo } from '../utils/returnTo'

/** 오픈페이지·로그인 페이지. 이미 로그인했으면 가려던 화면(없으면 내 게임)으로 보낸다 */
export function GuestOnly({ children }: { children: ReactNode }) {
  const { data: me, isPending } = useMe()

  if (isPending) return <LoadingSpinner />
  if (me) return <Navigate to={peekReturnTo() ?? '/games'} replace />
  return children
}
