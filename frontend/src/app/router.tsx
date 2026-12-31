import { createBrowserRouter, type RouteObject } from 'react-router-dom'
import { Layout } from './Layout'
import { AccountPage, ForgotPasswordPage, GuestOnly, LoginPage, RequireAuth, ResetPasswordPage, SignupPage } from '@/features/auth'
import { GameListPage } from '@/features/game/components/GameListPage'
import { GameDetailPage } from '@/features/game/components/GameDetailPage'
import { ImportPage } from '@/features/game/components/ImportPage'
import { OpenPage } from '@/features/openpage'
import { PuzzlePage } from '@/features/puzzle/components/PuzzlePage'
import { PatchNotePage } from '@/features/patchnote'

export const routes: RouteObject[] = [
  {
    path: '/',
    element: <Layout />,
    children: [
      { index: true, element: <GuestOnly><OpenPage /></GuestOnly> },
      { path: 'login', element: <GuestOnly><LoginPage /></GuestOnly> },
      { path: 'signup', element: <GuestOnly><SignupPage /></GuestOnly> },
      // 재설정은 메일의 링크로 연다. 로그인한 브라우저에서 열어도 바꾸거나 링크를 다시 받을 수 있어야 한다
      { path: 'forgot-password', element: <ForgotPasswordPage /> },
      { path: 'reset-password', element: <ResetPasswordPage /> },
      { path: 'patch-notes', element: <PatchNotePage /> },
      {
        // 여기에 넣은 화면은 로그인해야 열린다
        element: <RequireAuth />,
        children: [
          { path: 'games', element: <GameListPage /> },
          { path: 'games/:id', element: <GameDetailPage /> },
          { path: 'puzzles', element: <PuzzlePage /> },
          { path: 'import', element: <ImportPage /> },
          { path: 'account', element: <AccountPage /> },
        ],
      },
    ],
  },
]

export const router = createBrowserRouter(routes)
