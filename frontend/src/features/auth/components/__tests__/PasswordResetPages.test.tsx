import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Link } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { ForgotPasswordPage } from '../ForgotPasswordPage'
import { ResetPasswordPage } from '../ResetPasswordPage'

describe('ForgotPasswordPage', () => {
  async function request(respond: () => Response) {
    server.use(http.post('/api/auth/password-reset', respond))
    renderWithProviders(<ForgotPasswordPage />, { initialEntries: ['/forgot-password'] })
    await userEvent.type(screen.getByLabelText('이메일'), 'alice@example.com{Enter}')
  }

  it('보내면 메일을 확인하라고 알리고, 60초 동안 다시 보내기가 꺼진다', async () => {
    await request(() => new HttpResponse(null, { status: 204 }))
    expect(await screen.findByRole('heading', { name: '메일을 확인해 주세요' })).toBeInTheDocument()
    expect(screen.getByText('alice@example.com')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /메일 다시 보내기\s*\d+초/ })).toBeDisabled()
  })

  it('너무 자주 요청했으면 언제 다시 할 수 있는지 알린다', async () => {
    await request(() => HttpResponse.json({}, { status: 429, headers: { 'Retry-After': '1800' } }))
    expect(await screen.findByRole('alert')).toHaveTextContent('메일을 너무 많이 요청했습니다. 30분 뒤에 다시 시도해 주세요.')
  })

  it('이메일 모양이 아니면 보내지 않는다', async () => {
    renderWithProviders(<ForgotPasswordPage />)
    await userEvent.type(screen.getByLabelText('이메일'), 'alice{Enter}')
    expect(screen.getByLabelText('이메일')).toHaveAccessibleDescription('이메일 주소를 확인해 주세요.')
  })
})

describe('ResetPasswordPage', () => {
  const LINK_UNUSABLE = '이 링크는 더 쓸 수 없습니다. 재설정 메일을 다시 받아 주세요.'

  async function confirm(respond: () => Response, password = 'password-2') {
    const received = vi.fn()
    server.use(
      http.post('/api/auth/password-reset/confirm', async ({ request }) => {
        received(await request.json())
        return respond()
      }),
    )
    renderWithProviders(<ResetPasswordPage />, { initialEntries: ['/reset-password#token=aB3-_x'] })
    await userEvent.type(screen.getByLabelText('비밀번호'), `${password}{Enter}`)
    return received
  }

  it('링크에 담긴 토큰과 새 비밀번호를 보낸다', async () => {
    const received = await confirm(() => new HttpResponse(null, { status: 204 }))
    await vi.waitFor(() => expect(received).toHaveBeenCalledWith({ token: 'aB3-_x', password: 'password-2' }))
  })

  it('짧은 비밀번호는 보내지 않는다', async () => {
    const received = await confirm(() => new HttpResponse(null, { status: 204 }), '1234567')
    expect(screen.getByLabelText('비밀번호')).toHaveAccessibleDescription('비밀번호는 8자 이상이어야 합니다.')
    expect(received).not.toHaveBeenCalled()
  })

  it('만료됐거나 이미 쓴 링크면 다시 받게 한다', async () => {
    await confirm(() => HttpResponse.json({}, { status: 410 }))
    expect(await screen.findByRole('alert')).toHaveTextContent(LINK_UNUSABLE)
    expect(screen.getByRole('link', { name: '재설정 메일 받기' })).toHaveAttribute('href', '/forgot-password')
  })

  it('쓸 수 없는 링크를 본 탭에서 새 링크를 열면 새로 시작한다', async () => {
    server.use(http.post('/api/auth/password-reset/confirm', () => HttpResponse.json({}, { status: 410 })))
    renderWithProviders(
      <>
        <ResetPasswordPage />
        <Link to="/reset-password#token=new">새 메일의 링크</Link>
      </>,
      { initialEntries: ['/reset-password#token=old'] },
    )
    await userEvent.type(screen.getByLabelText('비밀번호'), 'password-2{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent(LINK_UNUSABLE)

    await userEvent.click(screen.getByRole('link', { name: '새 메일의 링크' }))

    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByLabelText('비밀번호')).toHaveValue('')
  })

  it('서버 오류면 링크 탓으로 돌리지 않고 다시 시도하게 한다', async () => {
    await confirm(() => HttpResponse.json({}, { status: 500 }))
    expect(await screen.findByRole('alert')).toHaveTextContent('비밀번호 변경에 실패했습니다. 다시 시도해 주세요.')
    expect(screen.getByLabelText('비밀번호')).toHaveValue('password-2')
  })

  it.each(['/reset-password', '/reset-password#token='])('토큰이 없는 주소(%s)는 쓸 수 없는 링크다', (path) => {
    renderWithProviders(<ResetPasswordPage />, { initialEntries: [path] })
    expect(screen.getByRole('alert')).toHaveTextContent(LINK_UNUSABLE)
  })
})
