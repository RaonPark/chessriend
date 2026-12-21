import { describe, it, expect, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { EvalGraph } from '../EvalGraph'

const POINTS = [
  { moveIndex: 0, whitePercent: 52, classification: null },
  { moveIndex: 1, whitePercent: 80, classification: 'blunder' as const },
  { moveIndex: 2, whitePercent: 78, classification: 'inaccuracy' as const },
  { moveIndex: 3, whitePercent: 40, classification: 'mistake' as const },
  { moveIndex: 4, whitePercent: 45, classification: null },
]

describe('EvalGraph', () => {
  it('블런더·실수 자리에만 점을 찍는다', () => {
    render(<EvalGraph points={POINTS} totalMoves={5} currentIndex={-1} onSelect={() => {}} />)

    const dots = screen.getAllByTestId('eval-graph-dot')
    expect(dots.map((d) => d.title)).toEqual(['Blunder', 'Mistake'])
    // 2번째 수(인덱스 1) = 가로 25%, 백 승률 80% = 위에서 20%
    expect(dots[0]).toHaveStyle({ left: '25%', top: '20%' })
  })

  it('지금 보는 수에 세로선을 긋고, 시작 포지션에서는 긋지 않는다', () => {
    const { rerender } = render(<EvalGraph points={POINTS} totalMoves={5} currentIndex={2} onSelect={() => {}} />)
    expect(screen.getByTestId('eval-graph-cursor')).toHaveStyle({ left: '50%' })

    rerender(<EvalGraph points={POINTS} totalMoves={5} currentIndex={-1} onSelect={() => {}} />)
    expect(screen.queryByTestId('eval-graph-cursor')).not.toBeInTheDocument()
  })

  it('누른 자리에 가장 가까운 수로 이동한다', () => {
    const onSelect = vi.fn()
    render(<EvalGraph points={POINTS} totalMoves={5} currentIndex={0} onSelect={onSelect} />)
    const graph = screen.getByRole('button', { name: /평가 그래프/ })
    graph.getBoundingClientRect = () => ({ left: 100, width: 400, top: 0, height: 48, right: 500, bottom: 48, x: 100, y: 0, toJSON: () => ({}) })

    fireEvent.click(graph, { clientX: 100 + 400 * 0.74 }) // 74% → 인덱스 2.96 → 3
    expect(onSelect).toHaveBeenLastCalledWith(3)

    fireEvent.click(graph, { clientX: 9999 }) // 범위 밖은 마지막 수
    expect(onSelect).toHaveBeenLastCalledWith(4)
  })
})
