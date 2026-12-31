import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { leaveTo } from '../../utils/leaveTo'
import { GuestOnly } from '../GuestOnly'
import { SignupPage } from '../SignupPage'

vi.mock('../../utils/leaveTo', () => ({ leaveTo: vi.fn() }))

const STORAGE_KEY = 'chessriend-signup'
const noContent = () => new HttpResponse(null, { status: 204 })
const failWith = (status: number, headers?: Record<string, string>) => () => HttpResponse.json({}, { status, headers })

const code = () => screen.getByLabelText('인증 코드 6자리')
const slots = () => [...document.querySelectorAll('.code-slots > span')].map((slot) => slot.textContent || '_').join('')
const clickButton = (name: string | RegExp) => userEvent.click(screen.getByRole('button', { name }))

function renderPage() {
  return renderWithProviders(<SignupPage />, { initialEntries: ['/signup'] })
}

async function fillAndSubmit(email = 'alice@example.com', password = 'password-1') {
  await userEvent.type(screen.getByLabelText('이메일'), email)
  await userEvent.type(screen.getByLabelText('비밀번호'), password)
  await clickButton('가입하기')
}

/** 코드 입력을 기다리던 탭을 새로고침한 상태 */
function renderCodeForm({ resendAt = 0 } = {}) {
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ signupId: 'signup-1', email: 'alice@example.com', resendAt }))
  return renderPage()
}

describe('SignupPage', () => {
  beforeEach(() => sessionStorage.clear())

  describe('가입하기', () => {
    it('보내면 코드 입력으로 넘어가고, 60초 동안 다시 받기가 꺼진다', async () => {
      const received = vi.fn()
      server.use(
        http.post('/api/auth/signup', async ({ request }) => {
          received(await request.json())
          return HttpResponse.json({ signupId: 'signup-1', resendAfterSeconds: 60 }, { status: 201 })
        }),
      )
      renderPage()
      await fillAndSubmit()

      expect(await screen.findByRole('heading', { name: '인증 코드 입력' })).toBeInTheDocument()
      expect(received).toHaveBeenCalledWith({ email: 'alice@example.com', password: 'password-1' })
      expect(screen.getByText('alice@example.com')).toBeInTheDocument()
      expect(screen.getByRole('button', { name: /코드 다시 받기\s*\d+초/ })).toBeDisabled()
      expect(code()).toHaveFocus()
    })

    it('규칙에 어긋나면 보내지 않고 칸 아래에 알린다', async () => {
      renderPage()
      await fillAndSubmit('alice@example', '1234567')
      expect(screen.getByLabelText('이메일')).toHaveAccessibleDescription('이메일 주소를 확인해 주세요.')
      expect(screen.getByLabelText('비밀번호')).toHaveAccessibleDescription('비밀번호는 8자 이상이어야 합니다.')
    })

    it.each([
      [failWith(503), '메일 발송에 실패했습니다. 다시 시도해 주세요.'],
      [failWith(429, { 'Retry-After': '61' }), '메일을 너무 많이 요청했습니다. 2분 뒤에 다시 시도해 주세요.'],
    ])('메일을 보내지 못하면 입력한 값을 두고 알린다 (%#)', async (respond, message) => {
      server.use(http.post('/api/auth/signup', respond))
      renderPage()
      await fillAndSubmit()
      expect(await screen.findByRole('alert')).toHaveTextContent(message)
      expect(screen.getByLabelText('이메일')).toHaveValue('alice@example.com')
    })
  })

  describe('인증 코드', () => {
    it('밑줄 여섯 개에 숫자가 채워지고, 붙여 넣은 코드에서 숫자만 남긴다', async () => {
      renderCodeForm()
      expect(slots()).toBe('______')
      await userEvent.type(code(), '41a8')
      expect(slots()).toBe('418___')
      await userEvent.clear(code())
      await userEvent.click(code())
      await userEvent.paste('418-203 9')
      expect(slots()).toBe('418203')
    })

    it('맞으면 가입을 끝내고 기다리던 가입을 지운다', async () => {
      const received = vi.fn()
      server.use(
        http.post('/api/auth/signup/verify', async ({ request }) => {
          received(await request.json())
          return noContent()
        }),
      )
      renderCodeForm()
      await userEvent.type(code(), '418203{Enter}')

      await waitFor(() => expect(sessionStorage.getItem(STORAGE_KEY)).toBeNull())
      expect(received).toHaveBeenCalledExactlyOnceWith({ signupId: 'signup-1', code: '418203' })
    })

    it('가입은 됐는데 내 정보를 읽지 못하면, 실패라고 하지 않고 페이지를 새로 연다', async () => {
      let signedUp = false
      server.use(
        http.get('/api/users/me', () => HttpResponse.json({}, { status: signedUp ? 503 : 401 })),
        http.post('/api/auth/refresh', failWith(401)),
        http.post('/api/auth/signup/verify', () => {
          signedUp = true
          return noContent()
        }),
      )
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ signupId: 'signup-1', email: 'alice@example.com', resendAt: 0 }))
      renderWithProviders(<GuestOnly><SignupPage /></GuestOnly>, { initialEntries: ['/signup'] })
      await userEvent.type(await screen.findByLabelText('인증 코드 6자리'), '418203{Enter}')

      await waitFor(() => expect(leaveTo).toHaveBeenCalledExactlyOnceWith('/'))
      expect(sessionStorage.getItem(STORAGE_KEY)).toBeNull()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('코드를 너무 많이 틀려 막혔으면 언제 다시 할 수 있는지 알린다', async () => {
      server.use(http.post('/api/auth/signup/verify', failWith(429, { 'Retry-After': '82801' })))
      renderCodeForm()
      await userEvent.type(code(), '000000{Enter}')
      expect(await screen.findByRole('alert')).toHaveTextContent('코드를 너무 많이 틀렸습니다. 24시간 뒤에 다시 시도해 주세요.')
    })

    it('여섯 자리를 채우지 않으면 보내지 않는다', async () => {
      renderCodeForm()
      await userEvent.type(code(), '418{Enter}')
      expect(screen.getByRole('alert')).toHaveTextContent('코드 6자리를 입력해 주세요.')
    })

    it('틀리면 알리고, 다시 치면 여섯 자리가 새로 바뀐다', async () => {
      server.use(http.post('/api/auth/signup/verify', failWith(400)))
      renderCodeForm()
      await userEvent.type(code(), '000000')
      await clickButton('확인')

      expect(await screen.findByRole('alert')).toHaveTextContent('코드가 맞지 않습니다.')
      expect(code()).toHaveFocus()
      await userEvent.keyboard('4')
      expect(slots()).toBe('4_____')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })

    it('더 쓸 수 없는 코드면 입력칸을 없애고, 다시 받으면 돌아온다', async () => {
      server.use(
        http.post('/api/auth/signup/verify', failWith(410)),
        http.post('/api/auth/signup/resend', () => HttpResponse.json({ resendAfterSeconds: 60 })),
      )
      renderCodeForm()
      await userEvent.type(code(), '418203{Enter}')

      expect(await screen.findByRole('alert')).toHaveTextContent('이 코드는 더 쓸 수 없습니다. 코드를 다시 받아 주세요.')
      expect(screen.queryByLabelText('인증 코드 6자리')).not.toBeInTheDocument()

      await clickButton('코드 다시 받기')
      expect(await screen.findByLabelText('인증 코드 6자리')).toHaveValue('')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
      expect(screen.getByRole('button', { name: /코드 다시 받기\s*\d+초/ })).toBeDisabled()
    })

    it('이미 가입된 이메일이면 알리고 로그인으로 보낸다. 다 쓴 가입은 새로고침해도 다시 나오지 않는다', async () => {
      server.use(http.post('/api/auth/signup/verify', failWith(409)))
      renderCodeForm()
      await userEvent.type(code(), '418203{Enter}')

      expect(await screen.findByRole('alert')).toHaveTextContent('이미 가입된 이메일입니다. 로그인해 주세요.')
      expect(screen.getByRole('link', { name: '로그인하기' })).toHaveAttribute('href', '/login')
      expect(screen.queryByLabelText('인증 코드 6자리')).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /코드 다시 받기/ })).not.toBeInTheDocument()
      expect(sessionStorage.getItem(STORAGE_KEY)).toBeNull()

      await clickButton('이메일 바꾸기')
      expect(screen.getByRole('heading', { name: '회원가입' })).toBeInTheDocument()
    })

    it('다시 받기에 실패한 문구가 다음 코드 확인 결과를 가리지 않는다', async () => {
      server.use(
        http.post('/api/auth/signup/resend', failWith(503)),
        http.post('/api/auth/signup/verify', failWith(400)),
      )
      renderCodeForm()
      await clickButton('코드 다시 받기')
      expect(await screen.findByRole('alert')).toHaveTextContent('메일 발송에 실패했습니다. 다시 시도해 주세요.')

      await userEvent.type(code(), '000000{Enter}')
      await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('코드가 맞지 않습니다.'))
    })

    it('하루가 지나 가입이 지워졌으면 처음부터 다시 하게 한다', async () => {
      server.use(http.post('/api/auth/signup/resend', failWith(410)))
      renderCodeForm()
      await clickButton('코드 다시 받기')
      expect(await screen.findByRole('alert')).toHaveTextContent('가입 시간이 지났습니다. 다시 가입해 주세요.')

      await clickButton('다시 가입하기')
      expect(screen.getByRole('heading', { name: '회원가입' })).toBeInTheDocument()
      expect(sessionStorage.getItem(STORAGE_KEY)).toBeNull()
    })

    it('이메일 바꾸기는 쳤던 이메일을 채운 가입 화면으로 돌아간다', async () => {
      renderCodeForm()
      await clickButton('이메일 바꾸기')
      expect(screen.getByLabelText('이메일')).toHaveValue('alice@example.com')
      expect(screen.getByLabelText('비밀번호')).toHaveValue('')
    })

    it('저장된 값이 깨졌으면 가입 화면부터 시작한다', () => {
      sessionStorage.setItem(STORAGE_KEY, '{"signupId":1}')
      renderPage()
      expect(screen.getByRole('heading', { name: '회원가입' })).toBeInTheDocument()
    })
  })
})
