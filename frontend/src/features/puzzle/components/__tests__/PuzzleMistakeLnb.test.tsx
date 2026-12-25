import { describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMistakeCounts } from '@/test/mocks/fixtures'
import { PuzzleMistakeLnb } from '../PuzzleMistakeLnb'
import type { MistakeCountsResponse, MistakeFilter } from '../../types/puzzle'

function renderLnb(counts: MistakeCountsResponse | undefined, selected: MistakeFilter = null) {
  const onSelect = vi.fn()
  const onIncludeSolvedChange = vi.fn()
  render(
    <PuzzleMistakeLnb
      counts={counts}
      selected={selected}
      onSelect={onSelect}
      includeSolved={false}
      onIncludeSolvedChange={onIncludeSolvedChange}
    />,
  )
  return { onSelect, onIncludeSolvedChange, nav: screen.getByRole('navigation', { name: '퍼즐 분류' }) }
}

// 블런더 3개 중 2개 남음, 실수 4개 모두 풂 / 오프닝 0, 미들게임 5개 중 2개 남음, 엔드게임 2개 모두 풂
const COUNTS = createMistakeCounts({ blunder: [3, 2], mistake: [4, 0] }, { MIDDLEGAME: [5, 2], ENDGAME: [2, 0] })

describe('PuzzleMistakeLnb', () => {
  it('「모든 실수」 아래 종류별(블런더 → 실수)·장면별 갈래에 남은 퍼즐 수, 다 풀었으면 ✓, 퍼즐이 없는 장면은 숨긴다', () => {
    const { nav } = renderLnb(COUNTS)

    const buttons = within(nav).getAllByRole('button')
    expect(buttons.map((b) => b.textContent)).toEqual([
      '모든 실수2',
      '블런더??2',
      '실수?모두 풀었습니다',
      '미들게임2',
      '엔드게임모두 풀었습니다',
    ])
    expect(within(nav).getByRole('button', { name: /^모든 실수/ })).toHaveAttribute('aria-current', 'true')
    expect(within(nav).getByText('종류별')).toBeInTheDocument()
    expect(within(nav).getByText('장면별')).toBeInTheDocument()
    expect(within(nav).getAllByText('남은 퍼즐')).toHaveLength(2)
    expect(within(nav).queryByRole('button', { name: /^오프닝/ })).not.toBeInTheDocument()
  })

  it('항목을 누르면 그 하나만 넘기고, 고른 항목만 표시한다', async () => {
    const user = userEvent.setup()
    const { nav, onSelect } = renderLnb(COUNTS, { phase: 'MIDDLEGAME' })

    expect(within(nav).getByRole('button', { name: /^미들게임/ })).toHaveAttribute('aria-current', 'true')
    expect(within(nav).getByRole('button', { name: /^모든 실수/ })).not.toHaveAttribute('aria-current')

    await user.click(within(nav).getByRole('button', { name: /^블런더/ }))
    await user.click(within(nav).getByRole('button', { name: /^엔드게임/ }))
    await user.click(within(nav).getByRole('button', { name: /^모든 실수/ }))

    expect(onSelect.mock.calls).toEqual([[{ classification: 'blunder' }], [{ phase: 'ENDGAME' }], [null]])
  })

  it('「푼 퍼즐 포함」 스위치를 켜면 true 를 넘긴다', async () => {
    const user = userEvent.setup()
    const { nav, onIncludeSolvedChange } = renderLnb(COUNTS)

    await user.click(within(nav).getByRole('switch', { name: '푼 퍼즐 포함' }))

    expect(onIncludeSolvedChange).toHaveBeenCalledWith(true)
  })

  it('퍼즐이 없거나 수를 아직 못 받았으면 「모든 실수」만 둔다', () => {
    const { nav } = renderLnb(createMistakeCounts())
    expect(within(nav).getAllByRole('button')).toHaveLength(1)
    expect(within(nav).queryByRole('switch')).not.toBeInTheDocument()
  })

  it('수를 아직 못 받았으면 숫자 없이 「모든 실수」만', () => {
    const { nav } = renderLnb(undefined)
    expect(within(nav).getByRole('button')).toHaveTextContent(/^모든 실수$/)
  })
})
