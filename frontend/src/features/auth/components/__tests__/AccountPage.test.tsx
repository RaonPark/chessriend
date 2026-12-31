import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createUser } from '@/test/mocks/fixtures'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import type { Account } from '../../types/account'
import { leaveTo } from '../../utils/leaveTo'
import { AccountPage } from '../AccountPage'

vi.mock('../../utils/leaveTo', () => ({ leaveTo: vi.fn() }))

const LINKED: Account = { hasPassword: true, google: { email: 'alice.kim@gmail.com' } }
const EMAIL_ONLY: Account = { hasPassword: true, google: null }
const GOOGLE_ONLY: Account = { hasPassword: false, google: { email: 'alice.kim@gmail.com' } }

const noContent = () => new HttpResponse(null, { status: 204 })
const status = (code: number, headers?: Record<string, string>) => () =>
  HttpResponse.json({ message: 'no' }, { status: code, headers })

/** 지금 주소를 화면에 적어 둔다 */
function Address() {
  const { pathname, search } = useLocation()
  return <span data-testid="address">{pathname + search}</span>
}

async function openPage(account: Account, search = '') {
  let current = account
  server.use(http.get('/api/users/me/account', () => HttpResponse.json(current)))
  renderWithProviders(<><AccountPage /><Address /></>, { initialEntries: [`/account${search}`] })
  await screen.findByText('이메일')
  return { serverHas: (next: Account) => { current = next } }
}

/** 요청 본문을 적어 두고 [respond] 로 답한다 */
function receive(method: 'post' | 'patch', path: string, respond: () => Response | Promise<Response>) {
  const body = vi.fn()
  server.use(
    http[method](path, async ({ request }) => {
      body(await request.json())
      return respond()
    }),
  )
  return body
}

/** 부를 때까지 답하지 않는 서버 */
function holdUntilAnswered(response: () => Response) {
  let answer = () => {}
  const answered = new Promise<void>((resolve) => { answer = resolve })
  return { respond: () => answered.then(response), answer: () => answer() }
}

const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))
const dialog = () => within(screen.getByRole('dialog'))

describe('AccountPage', () => {
  beforeEach(() => vi.mocked(leaveTo).mockClear())

  it('닉네임, 이메일, 비밀번호가 있는지, 연결된 구글 주소를 보여 준다', async () => {
    await openPage(LINKED)
    for (const text of ['Alice Kim', 'alice@example.com', '••••••••', 'alice.kim@gmail.com']) {
      expect(screen.getByText(text)).toBeInTheDocument()
    }
  })

  it.each([
    [EMAIL_ONLY, '연결 안 됨', '구글 연결'],
    [{ hasPassword: true, google: { email: null } }, '연결됨', '구글 연결 끊기'],
    [GOOGLE_ONLY, '없음', '비밀번호 만들기'],
  ] as const)('%o 이면 「%s」와 「%s」 버튼이 보인다', async (account, value, button) => {
    await openPage(account)
    expect(screen.getByText(value)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: button })).toBeInTheDocument()
  })

  it('불러오지 못하면 알리고 다시 시도할 수 있다', async () => {
    server.use(http.get('/api/users/me/account', status(500)))
    renderWithProviders(<AccountPage />)
    expect(await screen.findByText('계정을 불러오지 못했습니다.')).toBeInTheDocument()

    server.use(http.get('/api/users/me/account', () => HttpResponse.json(LINKED)))
    await click('다시 시도')
    expect(await screen.findByText('alice.kim@gmail.com')).toBeInTheDocument()
  })

  describe('닉네임', () => {
    const input = () => screen.getByLabelText('닉네임')

    it('저장하면 새 닉네임이 보이고 입력칸이 닫힌다', async () => {
      await openPage(LINKED)
      const body = receive('patch', '/api/users/me', () => HttpResponse.json(createUser({ nickname: '라온' })))
      await click('닉네임 바꾸기')
      expect(input()).toHaveValue('Alice Kim')
      await userEvent.clear(input())
      await userEvent.type(input(), '라온{Enter}')

      expect(await screen.findByText('라온')).toBeInTheDocument()
      expect(body).toHaveBeenCalledExactlyOnceWith({ nickname: '라온' })
      expect(screen.queryByLabelText('닉네임')).not.toBeInTheDocument()
    })

    it('비우면 보내지 않고 알린다. 취소하면 원래 닉네임이 그대로다', async () => {
      await openPage(LINKED)
      await click('닉네임 바꾸기')
      await userEvent.clear(input())
      await userEvent.type(input(), '  {Enter}')
      expect(input()).toHaveAccessibleDescription('닉네임을 입력해 주세요.')

      await click('취소')
      expect(screen.getByText('Alice Kim')).toBeInTheDocument()
    })

    it('실패하면 알리고 입력한 값을 남긴다', async () => {
      await openPage(LINKED)
      receive('patch', '/api/users/me', status(500))
      await click('닉네임 바꾸기')
      await userEvent.type(input(), '2{Enter}')
      expect(await screen.findByRole('alert')).toHaveTextContent('닉네임 변경에 실패했습니다. 다시 시도해 주세요.')
      expect(input()).toHaveValue('Alice Kim2')
    })
  })

  describe('비밀번호 바꾸기', () => {
    const current = () => screen.getByLabelText('지금 비밀번호')
    const next = () => screen.getByLabelText('새 비밀번호')

    async function submit(respond: () => Response | Promise<Response>, passwords = ['password-1', 'password-2']) {
      await openPage(LINKED)
      const body = receive('post', '/api/users/me/password', respond)
      await click('비밀번호 바꾸기')
      if (passwords[0]) await userEvent.type(current(), passwords[0])
      if (passwords[1]) await userEvent.type(next(), passwords[1])
      await click('바꾸기')
      return body
    }

    it('바꾸면 입력칸이 닫히고 알린다', async () => {
      const body = await submit(noContent)
      expect(await screen.findByRole('status')).toHaveTextContent('비밀번호를 바꿨습니다.')
      expect(body).toHaveBeenCalledExactlyOnceWith({ currentPassword: 'password-1', newPassword: 'password-2' })
      expect(screen.queryByLabelText('새 비밀번호')).not.toBeInTheDocument()
    })

    it('보내는 동안에는 취소할 수 없고, 그사이 다른 줄을 열어도 바뀐 것을 알린다', async () => {
      const server = holdUntilAnswered(noContent)
      await submit(server.respond)
      expect(screen.getByRole('button', { name: '취소' })).toBeDisabled()

      await click('닉네임 바꾸기')
      server.answer()
      expect(await screen.findByRole('status')).toHaveTextContent('비밀번호를 바꿨습니다.')
      expect(screen.getByLabelText('닉네임')).toBeInTheDocument()
    })

    it('지금 비밀번호가 틀리면 그 칸에 알리고, 고치기 시작하면 지운다', async () => {
      await submit(status(400))
      await waitFor(() => expect(current()).toHaveAccessibleDescription('비밀번호가 맞지 않습니다.'))
      expect(next()).toHaveValue('password-2')

      await userEvent.type(current(), 'x')
      expect(current()).toBeValid()
    })

    it('너무 많이 틀렸으면 언제 다시 할 수 있는지 알린다', async () => {
      await submit(status(429, { 'Retry-After': '600' }))
      await waitFor(() =>
        expect(current()).toHaveAccessibleDescription('비밀번호를 너무 많이 틀렸습니다. 10분 뒤에 다시 시도해 주세요.'))
    })

    it('서버 오류는 비밀번호가 틀린 것과 구분한다', async () => {
      await submit(status(500))
      expect(await screen.findByRole('alert')).toHaveTextContent('비밀번호 변경에 실패했습니다. 다시 시도해 주세요.')
      expect(current()).toBeValid()
    })

    it('비었거나 새 비밀번호가 짧으면 보내지 않는다', async () => {
      const body = await submit(noContent, ['', 'short'])
      expect(current()).toHaveAccessibleDescription('비밀번호를 입력해 주세요.')
      expect(next()).toHaveAccessibleDescription('비밀번호는 8자 이상이어야 합니다.')
      expect(body).not.toHaveBeenCalled()
    })
  })

  describe('비밀번호 만들기', () => {
    it('내 주소로 메일을 보내고, 다시 보낼 수 있을 때까지 버튼을 끈다', async () => {
      await openPage(GOOGLE_ONLY)
      const body = receive('post', '/api/auth/password-reset', noContent)
      await click('비밀번호 만들기')
      expect(await screen.findByRole('status')).toHaveTextContent('메일을 보냈습니다. 메일의 링크에서 비밀번호를 정해 주세요.')
      expect(body).toHaveBeenCalledExactlyOnceWith({ email: 'alice@example.com' })
      expect(screen.getByRole('button', { name: /^\d+초$/ })).toBeDisabled()
    })

    it('메일을 너무 많이 요청했으면 알린다', async () => {
      await openPage(GOOGLE_ONLY)
      receive('post', '/api/auth/password-reset', status(429, { 'Retry-After': '60' }))
      await click('비밀번호 만들기')
      expect(await screen.findByRole('alert')).toHaveTextContent('메일을 너무 많이 요청했습니다. 1분 뒤에 다시 시도해 주세요.')
    })
  })

  describe('구글 연결', () => {
    it('비밀번호를 확인하고 서버가 준 구글 주소로 떠난다', async () => {
      await openPage(EMAIL_ONLY)
      const body = receive('post', '/api/users/me/google/link', () =>
        HttpResponse.json({ authorizationUrl: 'https://accounts.google.com/x' }))
      await click('구글 연결')
      await userEvent.type(dialog().getByLabelText('비밀번호'), 'password-1{Enter}')

      await waitFor(() => expect(leaveTo).toHaveBeenCalledExactlyOnceWith('https://accounts.google.com/x'))
      expect(body).toHaveBeenCalledExactlyOnceWith({ password: 'password-1' })
    })

    it('확인하는 동안 취소하면 구글로 떠나지 않는다', async () => {
      await openPage(EMAIL_ONLY)
      let answer = () => {}
      const answered = vi.fn()
      receive('post', '/api/users/me/google/link', async () => {
        await new Promise<void>((resolve) => { answer = resolve })
        answered()
        return HttpResponse.json({ authorizationUrl: 'https://accounts.google.com/x' })
      })
      await click('구글 연결')
      await userEvent.type(dialog().getByLabelText('비밀번호'), 'password-1{Enter}')
      await screen.findByRole('button', { name: '확인 중...' })
      await userEvent.click(dialog().getByRole('button', { name: '취소' }))

      answer()
      await waitFor(() => expect(answered).toHaveBeenCalled())
      await new Promise((resolve) => setTimeout(resolve, 50))
      expect(leaveTo).not.toHaveBeenCalled()
    })

    it.each([
      ['linked', 'status', '구글 계정을 연결했습니다.'],
      ['used', 'alert', '다른 계정에 연결된 구글 계정입니다.'],
      ['failed', 'alert', '구글 연결에 실패했습니다. 다시 시도해 주세요.'],
    ])('?google=%s 로 돌아오면 알리고 주소에서 지운다', async (outcome, role, text) => {
      await openPage(LINKED, `?google=${outcome}`)
      expect(screen.getByRole(role)).toHaveTextContent(text)
      expect(screen.getByTestId('address')).toHaveTextContent(/^\/account$/)

      // 다음 일을 시작하면 지난 알림은 사라진다
      await click('닉네임 바꾸기')
      expect(screen.queryByText(text)).not.toBeInTheDocument()
    })

    it('모르는 결과는 무시한다', async () => {
      await openPage(LINKED, '?google=constructor')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  describe('구글 연결 끊기', () => {
    it('비밀번호를 확인하고 끊으면 「연결 안 됨」이 된다', async () => {
      const page = await openPage(LINKED)
      const body = receive('post', '/api/users/me/google/unlink', () => {
        page.serverHas(EMAIL_ONLY)
        return noContent()
      })
      await click('구글 연결 끊기')
      await userEvent.type(dialog().getByLabelText('비밀번호'), 'password-1')
      await userEvent.click(dialog().getByRole('button', { name: '끊기' }))

      expect(await screen.findByText('연결 안 됨')).toBeInTheDocument()
      expect(body).toHaveBeenCalledExactlyOnceWith({ password: 'password-1' })
      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    })

    it('보내는 동안에는 취소와 Esc로 닫히지 않는다', async () => {
      await openPage(LINKED)
      const server = holdUntilAnswered(noContent)
      receive('post', '/api/users/me/google/unlink', server.respond)
      await click('구글 연결 끊기')
      const escape = () => fireEvent(screen.getByRole('dialog'), new Event('cancel', { cancelable: true }))
      expect(escape()).toBe(true) // 막지 않았다
      await userEvent.type(dialog().getByLabelText('비밀번호'), 'password-1{Enter}')

      expect(await dialog().findByRole('button', { name: '확인 중...' })).toBeDisabled()
      expect(dialog().getByRole('button', { name: '취소' })).toBeDisabled()
      expect(escape()).toBe(false)
      server.answer()
      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    })

    it('비밀번호가 틀리면 창을 닫지 않고 알린다', async () => {
      await openPage(LINKED)
      receive('post', '/api/users/me/google/unlink', status(400))
      await click('구글 연결 끊기')
      await userEvent.type(dialog().getByLabelText('비밀번호'), 'wrong{Enter}')
      await waitFor(() =>
        expect(dialog().getByLabelText('비밀번호')).toHaveAccessibleDescription('비밀번호가 맞지 않습니다.'))
    })

    it('비밀번호가 없으면 먼저 만들라고 하고, 누르면 바로 메일을 보낸다', async () => {
      await openPage(GOOGLE_ONLY)
      const body = receive('post', '/api/auth/password-reset', noContent)
      await click('구글 연결 끊기')
      expect(dialog().getByText('비밀번호를 먼저 만들어 주세요.')).toBeInTheDocument()
      await userEvent.click(dialog().getByRole('button', { name: '비밀번호 만들기' }))

      expect(await screen.findByRole('status')).toHaveTextContent('메일을 보냈습니다.')
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

      // 방금 보냈으면 다시 보내지 않고 안내만 남긴다
      await click('구글 연결 끊기')
      await userEvent.click(dialog().getByRole('button', { name: '비밀번호 만들기' }))
      expect(screen.getByRole('status')).toBeInTheDocument()
      expect(body).toHaveBeenCalledTimes(1)
    })
  })
})
