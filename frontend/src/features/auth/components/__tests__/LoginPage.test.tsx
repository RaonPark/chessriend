import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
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

  it('모르는 error 값은 무시한다', () => {
    renderWithProviders(<LoginPage />, { initialEntries: ['/login?error=other'] })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})
