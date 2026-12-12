import { screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { renderWithProviders } from '@/test/test-utils'
import { usePatchNoteStore } from '../../stores/patchNoteStore'
import { PatchNoteNewBadge } from '../PatchNoteNewBadge'

// 기본 핸들러의 최신 버전은 1.2.1

describe('PatchNoteNewBadge', () => {
  beforeEach(() => {
    localStorage.clear()
    usePatchNoteStore.setState({ lastSeenVersion: null })
  })

  it('마지막으로 본 버전보다 새 버전이 있으면 N 을 보인다', async () => {
    usePatchNoteStore.setState({ lastSeenVersion: '1.2.0' })

    renderWithProviders(<PatchNoteNewBadge />)

    expect(await screen.findByText('N')).toBeInTheDocument()
    expect(screen.getByText('새 패치 노트')).toHaveClass('sr-only')
  })

  it('최신 버전을 봤으면 보이지 않는다', async () => {
    usePatchNoteStore.setState({ lastSeenVersion: '1.2.1' })

    const { container } = renderWithProviders(<PatchNoteNewBadge />)

    await waitFor(() => expect(container).toBeEmptyDOMElement())
  })

  it('처음 온 브라우저에는 보이지 않는다', async () => {
    const { container } = renderWithProviders(<PatchNoteNewBadge />)

    await waitFor(() => expect(usePatchNoteStore.getState().lastSeenVersion).toBe('1.2.1'))
    expect(container).toBeEmptyDOMElement()
  })
})
