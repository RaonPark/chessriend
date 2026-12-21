import { describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createPuzzleThemeCounts } from '@/test/mocks/fixtures'
import { PuzzleThemeLnb } from '../PuzzleThemeLnb'
import type { PuzzleTheme, PuzzleThemeCountsResponse } from '../../types/puzzle'

function renderLnb(counts: PuzzleThemeCountsResponse | undefined, selected: PuzzleTheme | null = null) {
  const onSelect = vi.fn()
  const onIncludeSolvedChange = vi.fn()
  render(
    <PuzzleThemeLnb
      counts={counts}
      selected={selected}
      onSelect={onSelect}
      includeSolved={false}
      onIncludeSolvedChange={onIncludeSolvedChange}
    />,
  )
  return { onSelect, onIncludeSolvedChange, nav: screen.getByRole('navigation', { name: '퍼즐 분류' }) }
}

// 포크 4개 중 3개 남음, 절대 핀 2개 중 1개 남음, 스큐어 2개 모두 풂, 체크메이트 1개 모두 풂
const COUNTS = createPuzzleThemeCounts(
  8,
  { FORK: 4, ABSOLUTE_PIN: 2, SKEWER: 2, CHECKMATE: 1 },
  { remainingCount: 4, remaining: { FORK: 3, ABSOLUTE_PIN: 1, SKEWER: 0, CHECKMATE: 0 } },
)

/** 메뉴 버튼 이름 (테마 이름 + 남은 수) 순서대로 */
function itemNames(container: HTMLElement) {
  return within(container)
    .getAllByRole('button')
    .map((button) => button.textContent)
}

describe('PuzzleThemeLnb', () => {
  it('「모든 퍼즐」에 남은 퍼즐 수, 테마는 남은 퍼즐이 많은 순서로, 퍼즐이 없는 테마는 숨긴다', () => {
    const { nav } = renderLnb(COUNTS)

    expect(within(nav).getByRole('button', { name: /모든 퍼즐/ })).toHaveTextContent('모든 퍼즐4')
    expect(within(nav).getByRole('button', { name: /모든 퍼즐/ })).toHaveAttribute('aria-current', 'true')
    expect(itemNames(nav).slice(1, 3)).toEqual(['포크3', '절대 핀1'])
    // 설명은 마우스를 올리면(title)
    expect(within(nav).getByRole('button', { name: /^포크/ })).toHaveAttribute('title', '한 기물이 두 목표를 동시에 노립니다')
    expect(within(nav).queryByRole('button', { name: /디스커버드 어택/ })).not.toBeInTheDocument()
  })

  it('다 푼 테마는 「완료한 테마」 아래에 접어 두고, 고른 테마가 거기 있으면 펼친다', async () => {
    const user = userEvent.setup()
    const { nav } = renderLnb(COUNTS)

    const summary = within(nav).getByText('완료한 테마')
    const details = summary.closest('details') as HTMLDetailsElement
    expect(details.open).toBe(false)
    expect(summary.parentElement).toHaveTextContent('완료한 테마2')
    // 스큐어(2개)가 체크메이트(1개)보다 위, 남은 수 대신 ✓
    expect(itemNames(details)).toEqual(['스큐어모두 풀었습니다', '체크메이트모두 풀었습니다'])

    await user.click(summary)
    expect(details.open).toBe(true)
  })

  it('고른 테마가 「완료한 테마」에 있으면 처음부터 펼쳐 둔다', () => {
    const { nav } = renderLnb(COUNTS, 'SKEWER')

    expect((within(nav).getByText('완료한 테마').closest('details') as HTMLDetailsElement).open).toBe(true)
    expect(within(nav).getByRole('button', { name: /^스큐어/ })).toHaveAttribute('aria-current', 'true')
    expect(within(nav).getByRole('button', { name: /모든 퍼즐/ })).not.toHaveAttribute('aria-current')
  })

  it('테마를 누르면 그 테마를, 「모든 퍼즐」을 누르면 null 을 넘긴다', async () => {
    const user = userEvent.setup()
    const { nav, onSelect } = renderLnb(COUNTS, 'FORK')

    await user.click(within(nav).getByRole('button', { name: /^절대 핀/ }))
    await user.click(within(nav).getByRole('button', { name: /모든 퍼즐/ }))

    expect(onSelect.mock.calls).toEqual([['ABSOLUTE_PIN'], [null]])
  })

  it('「푼 퍼즐 포함」 스위치를 켜면 true 를 넘긴다', async () => {
    const user = userEvent.setup()
    const { nav, onIncludeSolvedChange } = renderLnb(COUNTS)

    const toggle = within(nav).getByRole('switch', { name: '푼 퍼즐 포함' })
    expect(toggle).toHaveAttribute('aria-checked', 'false')
    await user.click(toggle)

    expect(onIncludeSolvedChange).toHaveBeenCalledWith(true)
  })

  it('퍼즐이 없거나 수를 아직 못 받았으면 「모든 퍼즐」만 둔다', () => {
    const { nav } = renderLnb(createPuzzleThemeCounts(0))
    expect(within(nav).getAllByRole('button')).toHaveLength(1)
    expect(within(nav).queryByRole('switch')).not.toBeInTheDocument()
  })
})
