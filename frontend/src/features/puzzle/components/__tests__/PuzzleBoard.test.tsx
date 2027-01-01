import { describe, it, expect, vi } from 'vitest'
import { render } from '@testing-library/react'
import { PuzzleBoard } from '../PuzzleBoard'

// jsdom 에선 칸 크기를 못 재 react-chessboard 가 throw → 넘겨받은 칸 스타일만 보는 대역
const board = vi.hoisted(() => ({ squareStyles: {} as Record<string, Record<string, unknown>> }))
vi.mock('react-chessboard', async (importOriginal) => ({
  ...(await importOriginal<typeof import('react-chessboard')>()),
  Chessboard: ({ options }: { options: { squareStyles: Record<string, Record<string, unknown>> } }) => {
    board.squareStyles = options.squareStyles
    return null
  },
}))

function renderBoard(props: Partial<React.ComponentProps<typeof PuzzleBoard>>) {
  render(
    <PuzzleBoard fen="" orientation="white" interactive lastMove={null} wrongMove={null} hintSquare={null} onMove={() => {}} {...props} />,
  )
}

describe('PuzzleBoard — 체크 표시', () => {
  // 백 나이트가 c7 에서 e8 킹과 a8 룩을 포크한 장면
  const CHECK = 'r3k3/2N5/8/8/8/8/8/6K1 b - - 2 2'

  it('체크인 장면이면 체크당한 킹의 칸도 강조한다', () => {
    renderBoard({ fen: CHECK, lastMove: { from: 'd5', to: 'c7' } })

    expect(Object.keys(board.squareStyles).sort()).toEqual(['c7', 'd5', 'e8'])
  })

  it('체크가 아니면 킹을 강조하지 않는다', () => {
    renderBoard({ fen: 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2' })

    expect(board.squareStyles).toEqual({})
  })

  it('힌트가 체크당한 킹을 가리키면 힌트 테두리와 체크 표시가 함께 보인다', () => {
    renderBoard({ fen: CHECK, hintSquare: 'e8' })

    expect(board.squareStyles.e8).toHaveProperty('boxShadow')
    expect(board.squareStyles.e8).toHaveProperty('backgroundImage')
  })
})
