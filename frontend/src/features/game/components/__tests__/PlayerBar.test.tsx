import { describe, it, expect } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import { PlayerBar } from '../PlayerBar'

const STATS = { counts: { brilliant: 0, only: 0, blunder: 2, mistake: 1, inaccuracy: 3 }, acpl: 42 }

describe('PlayerBar', () => {
  it('이름·레이팅·결과 배지를 표시한다', () => {
    render(<PlayerBar color="white" name="alice" rating={1500} badge={{ text: '승리 (1-0)', tone: 'win' }} stats={null} />)
    const bar = screen.getByTestId('player-bar-white')
    expect(within(bar).getByText('alice')).toBeInTheDocument()
    expect(within(bar).getByText('1500')).toBeInTheDocument()
    expect(within(bar).getByText('승리 (1-0)')).toBeInTheDocument()
  })

  it('분석 요약이 있으면 분류 개수를 기보 기호로, cp loss와 함께 표시한다 — 0개인 분류는 적지 않는다', () => {
    render(<PlayerBar color="black" name="bob" rating={null} badge={null} stats={STATS} />)
    const bar = screen.getByTestId('player-bar-black')
    // STATS: brilliant 0, only 0, blunder 2, mistake 1, inaccuracy 3
    expect(within(bar).queryByLabelText(/Brilliant/)).not.toBeInTheDocument()
    expect(within(bar).queryByLabelText(/Only move/)).not.toBeInTheDocument()
    expect(within(bar).getByLabelText('Blunder 2')).toHaveTextContent('??2')
    expect(within(bar).getByLabelText('Mistake 1')).toHaveTextContent('?1')
    expect(within(bar).getByLabelText('Inaccuracy 3')).toHaveTextContent('?!3')
    expect(screen.getByTestId('player-acpl-black')).toHaveTextContent('42')
    expect(within(bar).getByRole('button', { name: 'cp loss 설명' })).toBeInTheDocument()
  })

  it('분석 전에는 요약을 표시하지 않는다', () => {
    render(<PlayerBar color="black" name="bob" rating={1400} badge={null} stats={null} />)
    expect(screen.queryByLabelText(/Blunder/)).not.toBeInTheDocument()
    expect(screen.queryByText(/cp loss/)).not.toBeInTheDocument()
  })
})

describe('PlayerBar — 시계', () => {
  it('남은 시계를 표시하고, 둘 차례면 강조한다', () => {
    render(<PlayerBar color="white" name="alice" rating={null} badge={null} stats={null} clockMs={161_000} isToMove />)
    const clock = screen.getByTestId('player-clock-white')
    expect(clock).toHaveTextContent('2:41')
    expect(clock).toHaveAttribute('aria-label', '남은 시간 2:41 (둘 차례)')
  })

  it('시계 정보가 없으면 표시하지 않는다', () => {
    render(<PlayerBar color="black" name="bob" rating={null} badge={null} stats={null} />)
    expect(screen.queryByTestId('player-clock-black')).not.toBeInTheDocument()
  })
})

describe('PlayerBar — 잡은 기물', () => {
  it('잡은 기물과 기물 점수 우세를 표시한다', () => {
    render(
      <PlayerBar color="black" name="bob" rating={null} badge={null} stats={null} material={{ captured: ['q', 'p', 'p'], lead: 1 }} />,
    )
    const captured = screen.getByTestId('player-captured-black')
    expect(captured).toHaveAttribute('aria-label', '잡은 기물 3개, 기물 점수 +1')
    expect(captured).toHaveTextContent('+1')
  })

  it('잡은 기물이 없으면 표시하지 않는다', () => {
    render(<PlayerBar color="white" name="alice" rating={null} badge={null} stats={null} material={{ captured: [], lead: 0 }} />)
    expect(screen.queryByTestId('player-captured-white')).not.toBeInTheDocument()
  })
})
