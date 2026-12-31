import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { PromotionPicker } from '../PromotionPicker'

function setup(square: string, orientation: 'white' | 'black' = 'white') {
  const onSelect = vi.fn()
  const onCancel = vi.fn()
  const onBoardKey = vi.fn()
  window.addEventListener('keydown', onBoardKey)
  const view = render(
    <>
      <PromotionPicker square={square} orientation={orientation} onSelect={onSelect} onCancel={onCancel} />
      <button type="button">보드 밖</button>
    </>,
  )
  const cleanup = () => {
    view.unmount()
    window.removeEventListener('keydown', onBoardKey)
  }
  return { onSelect, onCancel, onBoardKey, cleanup, user: userEvent.setup() }
}

const labels = () => screen.getAllByRole('button').map((b) => b.getAttribute('aria-label')).filter(Boolean)
const column = () => screen.getByRole('button', { name: '퀸' }).parentElement as HTMLElement

describe('PromotionPicker', () => {
  it.each([
    ['퀸', 'q'],
    ['나이트', 'n'],
    ['룩', 'r'],
    ['비숍', 'b'],
  ])('%s → %s 한 번만 알리고 취소로 치지 않는다', async (name, piece) => {
    const { onSelect, onCancel, user, cleanup } = setup('e8')
    await user.click(screen.getByRole('button', { name }))
    expect(onSelect).toHaveBeenCalledExactlyOnceWith(piece)
    expect(onCancel).not.toHaveBeenCalled()
    cleanup()
  })

  // 퀸이 늘 도착 칸에 오고, 나머지는 보드 안쪽으로 펼친다
  it.each([
    ['백 시점 백 프로모션', 'b8', 'white', '12.5%', 'top-0', '퀸'],
    ['흑 시점 백 프로모션', 'b8', 'black', '75%', 'bottom-0', '비숍'],
    ['백 시점 흑 프로모션', 'h1', 'white', '87.5%', 'bottom-0', '비숍'],
    ['흑 시점 흑 프로모션', 'h1', 'black', '0%', 'top-0', '퀸'],
  ] as const)('%s: 도착 칸의 줄에 놓인다', (_, square, orientation, left, side, first) => {
    const { cleanup } = setup(square, orientation)
    expect(column()).toHaveStyle({ left })
    expect(column()).toHaveClass(side)
    expect(labels()[0]).toBe(first)
    cleanup()
  })

  it('보드의 다른 곳, 보드 밖, Esc 는 모두 취소다', async () => {
    const { onSelect, onCancel, onBoardKey, user, cleanup } = setup('e8')

    await user.click(screen.getByRole('dialog', { name: '프로모션 기물 선택' }))
    expect(onCancel).toHaveBeenCalledTimes(1)
    await user.click(screen.getByRole('button', { name: '보드 밖' }))
    expect(onCancel).toHaveBeenCalledTimes(2)
    await user.keyboard('{Escape}')
    expect(onCancel).toHaveBeenCalledTimes(3)

    expect(onSelect).not.toHaveBeenCalled()
    // Esc 가 보드 단축키(변형선 나가기)까지 가지 않는다
    expect(onBoardKey).not.toHaveBeenCalled()
    cleanup()
  })

  it('키보드로 고른다 — 퀸에서 시작해 ↑↓ 로 옮기고 Enter, 방향키는 수 이동으로 새지 않는다', async () => {
    const { onSelect, onBoardKey, user, cleanup } = setup('e8')
    expect(screen.getByRole('button', { name: '퀸' })).toHaveFocus()

    await user.keyboard('{ArrowUp}')
    expect(screen.getByRole('button', { name: '비숍' })).toHaveFocus()
    await user.keyboard('{ArrowDown}{ArrowDown}{ArrowLeft}')
    expect(screen.getByRole('button', { name: '나이트' })).toHaveFocus()
    expect(onBoardKey).not.toHaveBeenCalled()

    await user.keyboard('{Enter}')
    expect(onSelect).toHaveBeenCalledExactlyOnceWith('n')
    cleanup()
  })
})
