import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import { BoardBadge } from '../BoardBadge'

describe('BoardBadge', () => {
  it.each([
    ['brilliant', '!!', '탁월수 (!!)'],
    ['only', '!', '유일수 (!)'],
    ['blunder', '??', '블런더 (??)'],
    ['mistake', '?', '실수 (?)'],
    ['inaccuracy', '?!', '부정확한 수 (?!)'],
    ['interesting', '!?', '흥미로운 수 (!?)'],
  ] as const)('%s 는 기호 %s 와 한국어 이름을 갖는다', (kind, symbol, name) => {
    render(<BoardBadge kind={kind} square="e4" orientation="white" />)
    expect(screen.getByRole('img', { name })).toHaveTextContent(symbol)
  })

  it.each([
    ['good', '정답'],
    ['decent', '괜찮은 수'],
    ['bad', '오답'],
  ] as const)('퍼즐의 %s 는 기호 글자 없이 그림으로 보인다', (kind, name) => {
    render(<BoardBadge kind={kind} square="e4" orientation="white" />)
    expect(screen.getByRole('img', { name })).toHaveTextContent('')
  })

  it.each([
    ['h8', 'white', '100%', '0%'],
    ['a1', 'white', '12.5%', '87.5%'],
    ['h8', 'black', '12.5%', '87.5%'],
    ['a1', 'black', '100%', '0%'],
  ] as const)('%s, %s 시점: 도착 칸의 오른쪽 위 모서리에 놓인다', (square, orientation, left, top) => {
    render(<BoardBadge kind="mistake" square={square} orientation={orientation} />)
    expect(screen.getByRole('img')).toHaveStyle({ left, top })
  })
})
