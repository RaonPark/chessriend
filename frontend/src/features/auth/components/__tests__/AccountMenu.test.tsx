import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createUser } from '@/test/mocks/fixtures'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { leaveTo } from '../../utils/leaveTo'
import { AccountMenu } from '../AccountMenu'

vi.mock('../../utils/leaveTo', () => ({ leaveTo: vi.fn() }))

async function openMenu(nickname = 'alice kim') {
  renderWithProviders(<AccountMenu user={createUser({ nickname })} />)
  await userEvent.click(screen.getByRole('button', { name: '계정' }))
}

describe('AccountMenu', () => {
  beforeEach(() => vi.mocked(leaveTo).mockClear())

  it.each([['alice kim', 'A'], ['라온', '라'], ['😀 smile', '😀']])('%s 의 버튼에는 첫 글자 %s 가 보인다', (nickname, initial) => {
    renderWithProviders(<AccountMenu user={createUser({ nickname })} />)
    expect(screen.getByRole('button', { name: '계정' })).toHaveTextContent(initial)
  })

  it('누르면 이름과 이메일이 보이고, Esc나 바깥 클릭으로 닫힌다', async () => {
    await openMenu()
    expect(screen.getByRole('menu')).toHaveTextContent('alice kim')
    expect(screen.getByRole('menu')).toHaveTextContent('alice@example.com')

    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: '계정' }))
    await userEvent.click(document.body)
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('「계정」을 누르면 계정 페이지로 가고 메뉴가 닫힌다', async () => {
    await openMenu()
    const link = screen.getByRole('menuitem', { name: '계정' })
    expect(link).toHaveAttribute('href', '/account')
    await userEvent.click(link)
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('로그아웃하면 첫 화면을 새로 연다', async () => {
    let requested = false
    server.use(
      http.post('/api/auth/logout', () => {
        requested = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    await openMenu()

    await userEvent.click(screen.getByRole('menuitem', { name: '로그아웃' }))

    await waitFor(() => expect(leaveTo).toHaveBeenCalledWith('/'))
    expect(requested).toBe(true)
  })

  it('로그아웃에 실패하면 알리고 화면을 떠나지 않는다', async () => {
    server.use(http.post('/api/auth/logout', () => HttpResponse.json({ message: 'down' }, { status: 500 })))
    await openMenu()

    await userEvent.click(screen.getByRole('menuitem', { name: '로그아웃' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('로그아웃에 실패했습니다. 다시 시도해 주세요.')
    expect(leaveTo).not.toHaveBeenCalled()
  })
})
