import { describe, it, expect, beforeEach, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { GameBoard } from '../GameBoard'
import { useBoardStore } from '../../stores/boardStore'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 throw → 넘겨받은 옵션만 노출하는 대역
vi.mock('react-chessboard', () => ({
  Chessboard: ({ options }: { options: { position: string; squareStyles: Record<string, unknown> } }) => (
    <div data-testid="chessboard" data-highlighted={Object.keys(options.squareStyles).sort().join(',')} />
  ),
}))

const MOVES = [
  { number: 1, color: 'WHITE' as const, san: 'e4' },
  { number: 1, color: 'BLACK' as const, san: 'f6' },
]
const ev = (moveIndex: number, classification: 'inaccuracy' | null) => ({
  moveIndex, evalBefore: { cp: 0, mate: null }, evalAfter: { cp: 60, mate: null }, cpLoss: 60, classification,
})

describe('GameBoard — 수 피드백 배지', () => {
  beforeEach(() => {
    useBoardStore.getState().loadMoves(MOVES)
    useBoardStore.getState().setAnalysis({ evaluations: [ev(0, null), ev(1, 'inaccuracy')], depth: 18, analyzedAt: '' })
  })

  it('켜져 있으면 분류된 수의 도착 칸에 기호 배지를 붙인다', () => {
    useBoardStore.getState().goToMove(1)
    render(<GameBoard showMoveFeedback />)

    const badge = screen.getByTestId('move-feedback')
    expect(badge).toHaveTextContent('?!')
    expect(badge).toHaveAttribute('data-square', 'f6')
    expect(badge).toHaveAccessibleName('부정확한 수 (?!)')
  })

  it('꺼져 있으면 배지를 붙이지 않는다', () => {
    useBoardStore.getState().goToMove(1)
    render(<GameBoard showMoveFeedback={false} />)

    expect(screen.queryByTestId('move-feedback')).not.toBeInTheDocument()
  })

  it('분류가 없는 수와 변형선의 수에는 배지가 없다', () => {
    useBoardStore.getState().goToMove(0)
    const { unmount } = render(<GameBoard showMoveFeedback />)
    expect(screen.queryByTestId('move-feedback')).not.toBeInTheDocument()
    unmount()

    // 1...f6?! 자리에서 다른 수(1...e5)를 두어 변형선으로 들어간다
    useBoardStore.getState().makeMove('e7', 'e5')
    render(<GameBoard showMoveFeedback />)
    expect(useBoardStore.getState().isInVariation).toBe(true)
    expect(screen.queryByTestId('move-feedback')).not.toBeInTheDocument()
  })

  it('흑 시점이면 배지 위치를 뒤집는다', () => {
    useBoardStore.getState().goToMove(1)
    const { unmount } = render(<GameBoard showMoveFeedback orientation="white" />)
    // f6: 백 시점 → 6번째 칸의 오른쪽 끝(75%), 위에서 3번째 줄(25%)
    expect(screen.getByTestId('move-feedback')).toHaveStyle({ left: '75%', top: '25%' })
    unmount()

    render(<GameBoard showMoveFeedback orientation="black" />)
    // 흑 시점 → 왼쪽에서 3번째 칸의 오른쪽 끝(37.5%), 위에서 6번째 줄(62.5%)
    expect(screen.getByTestId('move-feedback')).toHaveStyle({ left: '37.5%', top: '62.5%' })
  })
})

describe('GameBoard — 방금 둔 수 강조', () => {
  it('방금 둔 수의 출발·도착 칸을 강조한다', () => {
    useBoardStore.getState().loadMoves(MOVES)
    useBoardStore.getState().goToMove(0)
    render(<GameBoard />)

    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-highlighted', 'e2,e4')
  })

  it('시작 포지션에서는 강조가 없다', () => {
    useBoardStore.getState().loadMoves(MOVES)
    render(<GameBoard />)

    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-highlighted', '')
  })
})
