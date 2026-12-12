import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { server } from '@/test/mocks/server'
import { renderWithProviders } from '@/test/test-utils'
import { usePatchNoteStore } from '../../stores/patchNoteStore'
import { PatchNotePage } from '../PatchNotePage'

// 기본 핸들러: 목록 1.2.1(패치) · 1.2.0 · 1.1.0, 글 본문은 "{제목} 본문"

describe('PatchNotePage', () => {
  beforeEach(() => {
    localStorage.clear()
    usePatchNoteStore.setState({ lastSeenVersion: null })
  })

  it('처음에는 최신 버전(1.2.1)의 글을 연다', async () => {
    renderWithProviders(<PatchNotePage />)

    expect(await screen.findByRole('heading', { level: 2, name: '탁월수 판정' })).toBeInTheDocument()
    expect(await screen.findByText('탁월수 판정 본문')).toBeInTheDocument()
    expect(screen.getByText('현재 버전')).toHaveTextContent('현재 버전 v1.2.1')
    expect(screen.getByText('최신')).toBeInTheDocument()
    expect(screen.getByText('패치')).toBeInTheDocument()
    expect(screen.getByText('2026.12.12')).toBeInTheDocument()
  })

  it('왼쪽 목록은 앞 두 자리로 묶고 지금 버전을 표시한다', async () => {
    renderWithProviders(<PatchNotePage />)

    const nav = await screen.findByRole('navigation', { name: '버전 목록' })
    expect(within(nav).getByText('v1.2')).toBeInTheDocument()
    expect(within(nav).getByText('v1.1')).toBeInTheDocument()
    expect(within(nav).getByRole('button', { name: /v1\.2\.1/ })).toHaveAttribute('aria-current', 'true')
    expect(within(nav).getByRole('button', { name: /v1\.1\.0/ })).not.toHaveAttribute('aria-current')
  })

  it('왼쪽에서 버전을 누르면 그 버전의 글로 바뀐다', async () => {
    const user = userEvent.setup()
    renderWithProviders(<PatchNotePage />)
    const nav = await screen.findByRole('navigation', { name: '버전 목록' })

    await user.click(within(nav).getByRole('button', { name: /v1\.1\.0/ }))

    expect(await screen.findByText('전술 퍼즐 본문')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: '전술 퍼즐' })).toBeInTheDocument()
    expect(screen.queryByText('최신')).not.toBeInTheDocument()
    expect(within(nav).getByRole('button', { name: /v1\.1\.0/ })).toHaveAttribute('aria-current', 'true')
  })

  it('글 끝의 이전·다음 버전 버튼으로 옮겨 간다 — 최신 글에는 다음 버전이 없다', async () => {
    const user = userEvent.setup()
    renderWithProviders(<PatchNotePage />)
    const siblings = await screen.findByRole('navigation', { name: '이전·다음 버전' })
    expect(within(siblings).queryByText('다음 버전 →')).not.toBeInTheDocument()

    await user.click(within(siblings).getByRole('button', { name: /이전 버전.*v1\.2\.0/ }))

    expect(await screen.findByText('오프닝 바리에이션별 보기 본문')).toBeInTheDocument()
    const moved = screen.getByRole('navigation', { name: '이전·다음 버전' })
    expect(within(moved).getByRole('button', { name: /다음 버전.*v1\.2\.1/ })).toBeInTheDocument()
    expect(within(moved).getByRole('button', { name: /이전 버전.*v1\.1\.0/ })).toBeInTheDocument()
  })

  it('화면을 열면 최신 버전을 본 것으로 기록한다', async () => {
    usePatchNoteStore.setState({ lastSeenVersion: '1.1.0' })

    renderWithProviders(<PatchNotePage />)

    await waitFor(() => expect(usePatchNoteStore.getState().lastSeenVersion).toBe('1.2.1'))
  })

  it('목록을 불러오는 동안 스피너를 보인다', async () => {
    renderWithProviders(<PatchNotePage />)

    expect(screen.getByRole('heading', { level: 1, name: '패치 노트' })).toBeInTheDocument()
    expect(document.querySelector('.animate-spin')).toBeInTheDocument()
    await screen.findByRole('navigation', { name: '버전 목록' })
  })

  it('목록을 못 받으면 에러와 다시 시도 — 다시 시도하면 목록이 나온다', async () => {
    let fail = true
    server.use(
      http.get('/api/patch-notes', () =>
        fail ? HttpResponse.json({ message: 'Error' }, { status: 500 }) : HttpResponse.json([]),
      ),
    )
    const user = userEvent.setup()
    renderWithProviders(<PatchNotePage />)

    expect(await screen.findByText('패치 노트를 불러오지 못했습니다.')).toBeInTheDocument()
    fail = false
    await user.click(screen.getByRole('button', { name: '다시 시도' }))

    expect(await screen.findByText('아직 패치 노트가 없습니다.')).toBeInTheDocument()
  })

  it('패치 노트가 하나도 없으면 빈 상태 — 현재 버전도 없다', async () => {
    server.use(http.get('/api/patch-notes', () => HttpResponse.json([])))

    renderWithProviders(<PatchNotePage />)

    expect(await screen.findByText('아직 패치 노트가 없습니다.')).toBeInTheDocument()
    expect(screen.queryByText('현재 버전')).not.toBeInTheDocument()
  })

  it('글 본문만 못 받으면 머리는 두고 본문 자리에 에러를 보인다', async () => {
    server.use(
      http.get('/api/patch-notes/:version', () => HttpResponse.json({ message: 'Error' }, { status: 500 })),
    )

    renderWithProviders(<PatchNotePage />)

    expect(await screen.findByText('패치 노트를 불러오지 못했습니다.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: '탁월수 판정' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: '버전 목록' })).toBeInTheDocument()
  })
})
