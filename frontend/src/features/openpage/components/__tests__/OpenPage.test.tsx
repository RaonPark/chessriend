import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '@/test/test-utils'
import { OpenPage } from '../OpenPage'

const panel = () => screen.getByRole('tabpanel')

describe('OpenPage', () => {
  it('처음에는 복기 예시가 보이고, 시작 버튼은 로그인 페이지로 간다', () => {
    renderWithProviders(<OpenPage />)
    expect(screen.getByRole('tab', { name: '복기' })).toHaveAttribute('aria-selected', 'true')
    expect(within(panel()).getByRole('img', { name: '복기 예시 화면' })).toHaveTextContent('21. Qxd7+')
    expect(screen.getByRole('link', { name: '무료로 시작하기' })).toHaveAttribute('href', '/login')
  })

  it.each([
    ['내 게임', '첫 퀸 희생 승리'],
    ['퍼즐', '34.Nc5'],
    ['가져오기', '총 4개 게임을 가져왔습니다.'],
  ])('%s 를 누르면 그 예시로 바뀐다', async (name, content) => {
    renderWithProviders(<OpenPage />)
    await userEvent.click(screen.getByRole('tab', { name }))
    expect(screen.getByRole('tab', { name })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tab', { name: '복기' })).toHaveAttribute('aria-selected', 'false')
    expect(within(panel()).getByRole('img', { name: `${name} 예시 화면` })).toHaveTextContent(content)
  })

  it('같은 항목을 다시 누르면 처음부터 다시 재생한다 (DOM을 새로 만든다)', async () => {
    renderWithProviders(<OpenPage />)
    const before = within(panel()).getByText('21. Qxd7+')
    await userEvent.click(screen.getByRole('tab', { name: '복기' }))
    expect(before).not.toBeInTheDocument()
    expect(within(panel()).getByText('21. Qxd7+')).toBeInTheDocument()
  })

  it('예시 화면에는 누르거나 입력할 수 있는 것이 없다', async () => {
    renderWithProviders(<OpenPage />)
    for (const tab of screen.getAllByRole('tab')) {
      await userEvent.click(tab)
      expect(panel().querySelectorAll('button, a, input, [tabindex]')).toHaveLength(0)
    }
  })
})
