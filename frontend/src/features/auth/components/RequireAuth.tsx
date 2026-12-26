import { useEffect } from 'react'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { useMe } from '../api/queries'
import { clearReturnTo, saveReturnTo } from '../utils/returnTo'

/** 로그인해야 열리는 화면을 감싸는 라우트. 로그인하지 않았으면 가려던 주소를 기억하고 로그인 페이지로 보낸다 */
export function RequireAuth() {
  const { data: me, error, refetch } = useMe()

  if (me) return <LoggedIn />
  if (me === null) return <GoToLogin />
  if (error) return <ErrorMessage message="로그인 상태를 확인하지 못했습니다." onRetry={() => refetch()} />
  return <LoadingSpinner />
}

/** 가려던 화면에 도착했으니 기억한 주소를 지운다 */
function LoggedIn() {
  useEffect(clearReturnTo, [])
  return <Outlet />
}

function GoToLogin() {
  const { pathname, search } = useLocation()
  const navigate = useNavigate()
  useEffect(() => {
    saveReturnTo(pathname + search)
    navigate('/login', { replace: true })
  }, [pathname, search, navigate])
  return null
}
