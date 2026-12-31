import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { createUser } from '@/test/mocks/fixtures'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import type { User } from '../../types/user'
import { AccountPage } from '../AccountPage'

const noContent = () => new HttpResponse(null, { status: 204 })
const status = (code: number, headers?: Record<string, string>) => () =>
  HttpResponse.json({ message: 'no' }, { status: code, headers })

async function openPage(user: Partial<User> = {}) {
  server.use(http.get('/api/users/me', () => HttpResponse.json(createUser(user))))
  renderWithProviders(<AccountPage />)
  await screen.findByText('이메일')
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

describe('AccountPage', () => {
  it('이메일로 가입했으면 닉네임, 이메일, 비밀번호를 보여 준다', async () => {
    await openPage()
    for (const text of ['Alice Kim', 'alice@example.com', '••••••••']) {
      expect(screen.getByText(text)).toBeInTheDocument()
    }
  })

  it('구글로 가입했으면 비밀번호 줄이 없다', async () => {
    await openPage({ hasPassword: false })
    expect(screen.getByRole('button', { name: '닉네임 바꾸기' })).toBeInTheDocument()
    expect(screen.queryByText('비밀번호')).not.toBeInTheDocument()
  })

  describe('닉네임', () => {
    const input = () => screen.getByLabelText('닉네임')

    it('저장하면 새 닉네임이 보이고 입력칸이 닫힌다', async () => {
      await openPage()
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
      await openPage()
      await click('닉네임 바꾸기')
      await userEvent.clear(input())
      await userEvent.type(input(), '  {Enter}')
      expect(input()).toHaveAccessibleDescription('닉네임을 입력해 주세요.')

      await click('취소')
      expect(screen.getByText('Alice Kim')).toBeInTheDocument()
    })

    it('실패하면 알리고 입력한 값을 남긴다', async () => {
      await openPage()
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
      await openPage()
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
})
