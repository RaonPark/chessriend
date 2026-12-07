import { createBrowserRouter, Navigate } from 'react-router-dom'
import { Layout } from './Layout'
import { GameListPage } from '@/features/game/components/GameListPage'
import { GameDetailPage } from '@/features/game/components/GameDetailPage'
import { ImportPage } from '@/features/game/components/ImportPage'
import { PuzzlePage } from '@/features/puzzle/components/PuzzlePage'

export const router = createBrowserRouter([
  {
    path: '/',
    element: <Layout />,
    children: [
      { index: true, element: <Navigate to="/games" replace /> },
      { path: 'games', element: <GameListPage /> },
      { path: 'games/:id', element: <GameDetailPage /> },
      { path: 'puzzles', element: <PuzzlePage /> },
      { path: 'import', element: <ImportPage /> },
    ],
  },
])
