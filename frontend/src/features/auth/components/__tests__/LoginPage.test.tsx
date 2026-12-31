import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { LoginPage } from '../LoginPage'

describe('LoginPage', () => {
  it('구글 로그인은 서버 주소로 바로 이동하는 링크다', () => {
    renderWithProviders(<LoginPage />, { initialEntries: ['/login'] })
    expect(screen.getByRole('link', { name: 'Google로 로그인' })).toHaveAttribute('href', '/api/auth/oauth2/authorization/google')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('구글 로그인에 실패해 돌아오면 알린다', () => {
    renderWithProviders(<LoginPage />, { initialEntries: ['/login?error=google'] })
    expect(screen.getByRole('alert')).toHaveTextContent('구글 로그인에 실패했습니다. 다시 시도해 주세요.')
  })

  it('이미 이메일로 가입한 주소라 거절됐으면 이메일로 로그인하라고 알린다', () => {
    renderWithProviders(<LoginPage />, { initialEntries: ['/login?error=registered'] })
    expect(screen.getByRole('alert')).toHaveTextContent('이메일과 비밀번호로 로그인해 주세요.')
  })

  it.each(['other', 'constructor'])('모르는 error 값은 무시한다: %s', (error) => {
    renderWithProviders(<LoginPage />, { initialEntries: [`/login?error=${error}`] })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  describe('이메일 로그인', () => {
    const email = () => screen.getByLabelText('이메일')
    const password = () => screen.getByLabelText('비밀번호')
    const submit = () => userEvent.click(screen.getByRole('button', { name: '로그인' }))

    async function logIn(response: () => Response | Promise<Response>) {
      const received = vi.fn()
      server.use(
        http.post('/api/auth/login', async ({ request }) => {
          received(await request.json())
          return response()
        }),
      )
      renderWithProviders(<LoginPage />, { initialEntries: ['/login'] })
      await userEvent.type(email(), 'alice@example.com')
      await userEvent.type(password(), 'short')
      await submit()
      return received
    }

    it('입력한 값을 그대로 보낸다. 비밀번호 길이는 로그인할 때 보지 않는다', async () => {
      const received = await logIn(() => new HttpResponse(null, { status: 204 }))
      expect(received).toHaveBeenCalledExactlyOnceWith({ email: 'alice@example.com', password: 'short' })
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('틀리면 알리고, 이메일은 남기고 비밀번호만 비운다', async () => {
      await logIn(() => HttpResponse.json({ message: 'no' }, { status: 401 }))

      expect(await screen.findByRole('alert')).toHaveTextContent('이메일 또는 비밀번호가 맞지 않습니다.')
      expect(email()).toHaveValue('alice@example.com')
      expect(password()).toHaveValue('')
      expect(password()).toBeInvalid()
    })

    it('막혔으면 남은 시간을 분으로 올려 알린다', async () => {
      await logIn(() => HttpResponse.json({}, { status: 429, headers: { 'Retry-After': '541' } }))
      expect(await screen.findByRole('alert')).toHaveTextContent('로그인을 너무 많이 시도했습니다. 10분 뒤에 다시 시도해 주세요.')
    })

    it('서버 오류와 네트워크 오류는 비밀번호가 틀린 것과 구분한다', async () => {
      await logIn(() => HttpResponse.error())
      expect(await screen.findByRole('alert')).toHaveTextContent('로그인에 실패했습니다. 다시 시도해 주세요.')
    })

    it('비었거나 이메일 모양이 아니면 보내지 않고 칸 아래에 알린다', async () => {
      renderWithProviders(<LoginPage />, { initialEntries: ['/login'] })
      await userEvent.type(email(), 'alice')
      await submit()
      expect(email()).toHaveAccessibleDescription('이메일 주소를 확인해 주세요.')
      expect(password()).toHaveAccessibleDescription('비밀번호를 입력해 주세요.')
    })
  })
})
