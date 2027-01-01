import { describe, it, expect, beforeEach, vi } from 'vitest'
import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { GameBoard } from '../GameBoard'
import { useBoardStore } from '../../stores/boardStore'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 throw → 넘겨받은 옵션만 노출하는 대역 (기물 그림은 진짜를 쓴다)
interface BoardOptions {
  position: string
  squareStyles: Record<string, unknown>
  onSquareClick: (args: { square: string }) => void
  onPieceDrop: (args: { sourceSquare: string; targetSquare: string | null; piece: { pieceType: string } }) => boolean
}
const board = vi.hoisted(() => ({ options: null as BoardOptions | null }))
vi.mock('react-chessboard', async (importOriginal) => ({
  ...(await importOriginal<typeof import('react-chessboard')>()),
  Chessboard: ({ options }: { options: BoardOptions }) => {
    board.options = options
    return (
      <div
        data-testid="chessboard"
        data-position={options.position}
        data-highlighted={Object.keys(options.squareStyles).sort().join(',')}
      />
    )
  },
}))

function drop(from: string, to: string, pieceType: string) {
  act(() => {
    board.options?.onPieceDrop({ sourceSquare: from, targetSquare: to, piece: { pieceType } })
  })
}

function clickSquare(square: string) {
  act(() => board.options?.onSquareClick({ square }))
}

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

  it('분류가 없는 수에 !?를 붙이면 !? 배지를 보인다', () => {
    useBoardStore.getState().goToMove(0)
    useBoardStore.getState().toggleInterestingMove()
    render(<GameBoard showMoveFeedback />)

    const badge = screen.getByTestId('move-feedback')
    expect(badge).toHaveAttribute('data-square', 'e4')
    expect(badge).toHaveAccessibleName('흥미로운 수 (!?)')
  })

  it('엔진 분류와 !?가 함께 있으면 엔진 분류를 보인다', () => {
    useBoardStore.getState().goToMove(1)
    useBoardStore.getState().toggleInterestingMove()
    render(<GameBoard showMoveFeedback />)

    expect(screen.getByTestId('move-feedback')).toHaveAccessibleName('부정확한 수 (?!)')
  })

  it('꺼져 있으면 !? 배지도 붙이지 않는다', () => {
    useBoardStore.getState().goToMove(0)
    useBoardStore.getState().toggleInterestingMove()
    render(<GameBoard showMoveFeedback={false} />)

    expect(screen.queryByTestId('move-feedback')).not.toBeInTheDocument()
  })

  it('저장된 변형선에서 !?를 붙인 수에도 배지를 보인다', () => {
    useBoardStore.getState().goToMove(0)
    useBoardStore.getState().makeMove('e7', 'e5')
    useBoardStore.getState().toggleInterestingMove()
    render(<GameBoard showMoveFeedback />)

    expect(useBoardStore.getState().isInVariation).toBe(true)
    const badge = screen.getByTestId('move-feedback')
    expect(badge).toHaveAttribute('data-square', 'e5')
    expect(badge).toHaveAccessibleName('흥미로운 수 (!?)')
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

describe('GameBoard — 체크 표시', () => {
  const load = (...sans: string[]) => {
    useBoardStore.getState().loadMoves(
      sans.map((san, i) => ({ number: Math.floor(i / 2) + 1, color: i % 2 === 0 ? ('WHITE' as const) : ('BLACK' as const), san })),
    )
    useBoardStore.getState().goToMove(sans.length - 1)
  }

  it('체크인 장면이면 체크당한 킹의 칸도 강조한다', () => {
    load('e4', 'f5', 'Qh5+')
    render(<GameBoard />)

    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-highlighted', 'd1,e8,h5')
  })

  it('체크를 막으면 강조가 사라진다', () => {
    load('e4', 'f5', 'Qh5+', 'g6')
    render(<GameBoard />)

    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-highlighted', 'g6,g7')
  })

  it('변형선에서 둔 체크에도 표시한다', () => {
    load('e4', 'f5')
    useBoardStore.getState().setAnalysis({ evaluations: [], depth: 18, analyzedAt: '' })
    render(<GameBoard />)

    drop('d1', 'h5', 'wQ')

    expect(useBoardStore.getState().isInVariation).toBe(true)
    expect(screen.getByTestId('chessboard')).toHaveAttribute('data-highlighted', 'd1,e8,h5')
  })

  it('체크당한 킹을 골라도 체크 표시가 선택 표시와 함께 남는다', () => {
    load('e4', 'e5', 'Bc4', 'Nc6', 'Bxf7+')
    render(<GameBoard />)

    clickSquare('e8')

    expect(board.options?.squareStyles).toHaveProperty('e8.backgroundColor')
    expect(board.options?.squareStyles).toHaveProperty('e8.backgroundImage')
  })
})

describe('GameBoard — 프로모션', () => {
  // 백 폰이 b7 까지 와서 a8 룩을 잡으며 프로모션할 수 있는 자리. 실전에서는 나이트로 프로모션했다
  const PROMOTION_MOVES = ['a4', 'b5', 'axb5', 'a6', 'bxa6', 'Bb7', 'axb7', 'h6', 'bxa8=N'].map((san, i) => ({
    number: Math.floor(i / 2) + 1,
    color: i % 2 === 0 ? ('WHITE' as const) : ('BLACK' as const),
    san,
  }))
  const picker = () => screen.queryByRole('dialog', { name: '프로모션 기물 선택' })
  const pieceAt = (fen: string) => fen[0] // FEN 첫 글자 = a8

  beforeEach(() => {
    useBoardStore.getState().loadMoves(PROMOTION_MOVES)
    useBoardStore.getState().setAnalysis({ evaluations: [], depth: 18, analyzedAt: '' })
    useBoardStore.getState().goToMove(7)
  })

  it('폰을 끝 칸에 놓으면 바로 퀸이 되지 않고 퀸·나이트·룩·비숍 중에서 고르게 한다', async () => {
    const before = useBoardStore.getState().currentFen
    render(<GameBoard />)

    drop('b7', 'a8', 'wP')

    expect(useBoardStore.getState().currentFen).toBe(before)
    const names = within(picker()!).getAllByRole('button').map((b) => b.getAttribute('aria-label'))
    expect(names).toEqual(['퀸', '나이트', '룩', '비숍'])
  })

  it.each([
    ['퀸', 'Q', 'bxa8=Q'],
    ['룩', 'R', 'bxa8=R'],
    ['비숍', 'B', 'bxa8=B'],
  ])('%s을(를) 고르면 그 기물로 바뀐다', async (name, letter, san) => {
    render(<GameBoard />)

    clickSquare('b7')
    clickSquare('a8')
    await userEvent.click(screen.getByRole('button', { name }))

    const state = useBoardStore.getState()
    expect(pieceAt(state.currentFen)).toBe(letter)
    expect(state.variationMoves).toEqual([san])
    expect(picker()).not.toBeInTheDocument()
  })

  it('실전과 같은 기물을 고르면 변형선을 만들지 않고 기보를 따라간다', async () => {
    render(<GameBoard />)

    drop('b7', 'a8', 'wP')
    await userEvent.click(screen.getByRole('button', { name: '나이트' }))

    const state = useBoardStore.getState()
    expect(state.isInVariation).toBe(false)
    expect(state.currentIndex).toBe(8)
    expect(pieceAt(state.currentFen)).toBe('N')
  })

  it('프로모션이 아닌 수는 고르는 창 없이 바로 둔다', () => {
    render(<GameBoard />)

    drop('g1', 'f3', 'wN')

    expect(picker()).not.toBeInTheDocument()
    expect(useBoardStore.getState().variationMoves).toEqual(['Nf3'])
  })

  it('폰이 갈 수 없는 끝 칸에 놓으면 고르는 창을 띄우지 않는다', () => {
    render(<GameBoard />)

    drop('b7', 'h8', 'wP')

    expect(picker()).not.toBeInTheDocument()
  })

  it('고르기 전에 다른 수로 넘어가면 고르는 창이 사라진다', () => {
    render(<GameBoard />)
    drop('b7', 'a8', 'wP')
    expect(picker()).toBeInTheDocument()

    act(() => useBoardStore.getState().goToMove(3))

    expect(picker()).not.toBeInTheDocument()
  })
})
