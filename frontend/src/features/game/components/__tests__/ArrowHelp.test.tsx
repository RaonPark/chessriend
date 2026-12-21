import { describe, it, expect } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ArrowHelp } from '../ArrowHelp'

describe('ArrowHelp', () => {
  it('아이콘에 마우스를 올리면 안내가 뜨고, 벗어나면 사라진다', async () => {
    render(<ArrowHelp />)
    const button = screen.getByRole('button', { name: '화살표 그리는 법' })
    expect(screen.queryByRole('tooltip')).not.toBeInTheDocument()

    await userEvent.hover(button)
    expect(screen.getByRole('tooltip')).toHaveTextContent('Shift + 우클릭 드래그')
    expect(screen.getByRole('tooltip')).not.toHaveTextContent('엔진 최선수')

    await userEvent.unhover(button)
    expect(screen.queryByRole('tooltip')).not.toBeInTheDocument()
  })

  it('키보드 포커스로도 뜨고, 엔진 최선수 화살표가 켜져 있으면 그 색도 안내한다', async () => {
    render(<ArrowHelp showBestMove />)

    await userEvent.tab()
    expect(screen.getByRole('button', { name: '화살표 그리는 법' })).toHaveFocus()
    expect(screen.getByRole('tooltip')).toHaveTextContent('엔진 최선수')
  })
})
