import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it } from 'vitest'
import { createUser } from '@/test/mocks/fixtures'
import { loggedOutHandlers } from '@/test/mocks/handlers'
import { server } from '@/test/mocks/server'
import { createAppQueryClient } from '../queryClient'
import { routes } from '../router'

function renderApp(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={createAppQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return { path: () => router.state.location.pathname + router.state.location.search }
}

const RETURN_TO = 'chessriend-return-to'
const header = () => within(screen.getByRole('banner'))

describe('접근 규칙', () => {
  beforeEach(() => sessionStorage.clear())

  describe('로그인하지 않았을 때', () => {
    beforeEach(() => server.use(...loggedOutHandlers))

    it('/ 는 오픈페이지이고, 메뉴 네 개와 로그인 버튼이 보인다', async () => {
      renderApp('/')

      expect(await screen.findByRole('link', { name: '무료로 시작하기' })).toHaveAttribute('href', '/login')
      for (const name of ['내 게임', '퍼즐', '가져오기', /패치 노트/]) {
        expect(header().getByRole('link', { name })).toBeInTheDocument()
      }
      expect(header().getByRole('link', { name: '로그인' })).toHaveAttribute('href', '/login')
      expect(header().queryByRole('button', { name: '계정' })).not.toBeInTheDocument()
      // 제목과 같은 문장이라 꼬리말에서는 뺀다
      expect(screen.getByRole('contentinfo')).not.toHaveTextContent('애정을')
    })

    it.each(['/games', '/games/100', '/puzzles', '/import', '/account'])('%s 는 로그인 페이지로 가고 가려던 주소를 기억한다', async (path) => {
      const app = renderApp(path)

      expect(await screen.findByRole('link', { name: 'Google로 로그인' })).toBeInTheDocument()
      expect(app.path()).toBe('/login')
      expect(sessionStorage.getItem(RETURN_TO)).toBe(path)
    })

    it('주소의 검색 조건까지 기억한다', async () => {
      renderApp('/games?folder=7')
      await screen.findByRole('link', { name: 'Google로 로그인' })
      expect(sessionStorage.getItem(RETURN_TO)).toBe('/games?folder=7')
    })

    it('오픈페이지에서 메뉴를 누르면 로그인 페이지로 간다. 로그인 페이지에는 로그인 버튼이 없다', async () => {
      const app = renderApp('/')
      await screen.findByRole('link', { name: '무료로 시작하기' })

      await userEvent.click(header().getByRole('link', { name: '퍼즐' }))

      await waitFor(() => expect(app.path()).toBe('/login'))
      expect(header().queryByRole('link', { name: '로그인' })).not.toBeInTheDocument()
    })

    it('패치 노트는 열린다', async () => {
      const app = renderApp('/patch-notes')
      expect(await screen.findByRole('heading', { name: '패치 노트' })).toBeInTheDocument()
      expect(app.path()).toContain('/patch-notes')
    })
  })

  describe('로그인했을 때', () => {
    it.each(['/', '/login', '/login?error=google'])('%s 는 내 게임으로 보낸다', async (path) => {
      const app = renderApp(path)
      await waitFor(() => expect(app.path()).toBe('/games'))
      expect(await header().findByRole('button', { name: '계정' })).toHaveTextContent('A')
      expect(header().queryByRole('link', { name: '로그인' })).not.toBeInTheDocument()
    })

    it('가려던 화면이 있으면 그리로 가고, 도착하면 잊는다', async () => {
      sessionStorage.setItem(RETURN_TO, '/import')
      const app = renderApp('/')
      await waitFor(() => expect(app.path()).toBe('/import'))
      await waitFor(() => expect(sessionStorage.getItem(RETURN_TO)).toBeNull())
    })
  })

  it('쓰는 중에 로그인이 끝나면 로그인 페이지로 보낸다', async () => {
    const app = renderApp('/import')
    await header().findByRole('button', { name: '계정' })
    server.use(
      ...loggedOutHandlers,
      http.get('/api/games', () => HttpResponse.json({ message: 'Login required' }, { status: 401 })),
    )

    await userEvent.click(header().getByRole('link', { name: '내 게임' }))

    await waitFor(() => expect(app.path()).toBe('/login'))
    expect(sessionStorage.getItem(RETURN_TO)).toBe('/games')
  })

  it('서버 오류는 로그아웃으로 보지 않는다 — 다시 시도할 수 있다', async () => {
    server.use(http.get('/api/users/me', () => HttpResponse.json({ message: 'down' }, { status: 500 })))
    const app = renderApp('/import')

    expect(await screen.findByText('로그인 상태를 확인하지 못했습니다.', {}, { timeout: 3000 })).toBeInTheDocument()
    expect(app.path()).toBe('/import')

    server.resetHandlers()
    await userEvent.click(screen.getByRole('button', { name: '다시 시도' }))
    expect(await header().findByRole('button', { name: '계정' })).toBeInTheDocument()
  })

  describe('이메일 로그인과 재설정', () => {
    const noContent = () => new HttpResponse(null, { status: 204 })

    /** 로그인하면 그때부터 내 정보가 읽히는 서버 */
    function serverThatLogsInBy(path: string) {
      server.use(
        ...loggedOutHandlers,
        http.post(path, () => {
          server.use(http.get('/api/users/me', () => HttpResponse.json(createUser())))
          return noContent()
        }),
      )
    }

    it('로그인하면 가려던 화면으로 간다', async () => {
      serverThatLogsInBy('/api/auth/login')
      const app = renderApp('/import')
      await userEvent.type(await screen.findByLabelText('이메일'), 'alice@example.com')
      await userEvent.type(screen.getByLabelText('비밀번호'), 'password-1{Enter}')

      await waitFor(() => expect(app.path()).toBe('/import'))
      expect(await header().findByRole('button', { name: '계정' })).toBeInTheDocument()
    })

    it('가입 코드가 맞으면 바로 로그인되어 내 게임으로 간다', async () => {
      serverThatLogsInBy('/api/auth/signup/verify')
      sessionStorage.setItem('chessriend-signup', JSON.stringify({ signupId: 's', email: 'alice@example.com', resendAt: 0 }))
      const app = renderApp('/signup')
      await userEvent.type(await screen.findByLabelText('인증 코드 6자리'), '418203{Enter}')
      await waitFor(() => expect(app.path()).toBe('/games'))
    })

    it('로그인한 채로 비밀번호를 바꿔도 로그인 페이지로 가서 새 비밀번호로 로그인하라고 알린다', async () => {
      server.use(http.post('/api/auth/password-reset/confirm', noContent))
      const app = renderApp('/reset-password#token=abc')
      await header().findByRole('button', { name: '계정' })
      server.use(...loggedOutHandlers)

      await userEvent.type(screen.getByLabelText('비밀번호'), 'password-2{Enter}')

      await waitFor(() => expect(app.path()).toBe('/login'))
      expect(await screen.findByRole('status')).toHaveTextContent('비밀번호를 바꿨습니다. 새 비밀번호로 로그인해 주세요.')
    })

    it('로그인했어도 재설정 메일을 다시 받을 수 있다', async () => {
      const app = renderApp('/reset-password')
      await userEvent.click(await screen.findByRole('link', { name: '재설정 메일 받기' }))
      expect(await screen.findByRole('heading', { name: '비밀번호 찾기' })).toBeInTheDocument()
      expect(app.path()).toBe('/forgot-password')
    })
  })
})
