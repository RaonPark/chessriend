import { screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { CurrentVersionLink } from '../CurrentVersionLink'

describe('CurrentVersionLink', () => {
  it('최신 버전을 패치 노트 링크로 보인다', async () => {
    renderWithProviders(<CurrentVersionLink />)

    expect(await screen.findByRole('link', { name: 'v1.2.1' })).toHaveAttribute('href', '/patch-notes')
  })

  it('목록을 못 받으면 아무것도 그리지 않는다', async () => {
    let called = false
    server.use(
      http.get('/api/patch-notes', () => {
        called = true
        return HttpResponse.json({ message: 'Error' }, { status: 500 })
      }),
    )

    const { container } = renderWithProviders(<CurrentVersionLink />)

    await waitFor(() => expect(called).toBe(true))
    expect(container).toBeEmptyDOMElement()
  })

  it('패치 노트가 없으면 아무것도 그리지 않는다', async () => {
    server.use(http.get('/api/patch-notes', () => HttpResponse.json([])))

    const { container } = renderWithProviders(<CurrentVersionLink />)

    await waitFor(() => expect(container).toBeEmptyDOMElement())
  })
})
