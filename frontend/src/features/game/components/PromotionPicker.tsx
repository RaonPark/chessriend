import { useEffect, useRef } from 'react'
import { defaultPieces } from 'react-chessboard'

/** 프로모션으로 고를 수 있는 기물 (UCI 다섯 번째 글자) */
export type PromotionPiece = 'q' | 'n' | 'r' | 'b'

const PIECES: { piece: PromotionPiece; label: string }[] = [
  { piece: 'q', label: '퀸' },
  { piece: 'n', label: '나이트' },
  { piece: 'r', label: '룩' },
  { piece: 'b', label: '비숍' },
]

interface PromotionPickerProps {
  /** 폰이 도착하는 끝 칸 (8랭크면 백, 1랭크면 흑의 프로모션) */
  square: string
  orientation: 'white' | 'black'
  onSelect: (piece: PromotionPiece) => void
  onCancel: () => void
}

/**
 * 프로모션 기물 고르기 — 보드를 덮고, 도착 칸부터 보드 안쪽으로 네 칸에 기물을 놓는다(퀸이 도착 칸).
 * 보드와 크기가 같은 `relative` 부모 안에 둔다. 다른 곳을 누르거나 Esc 면 취소, ↑↓ 로 옮긴다.
 */
export function PromotionPicker({ square, orientation, onSelect, onCancel }: PromotionPickerProps) {
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    ref.current?.querySelector<HTMLButtonElement>('[data-piece="q"]')?.focus()
  }, [])

  useEffect(() => {
    function handlePointerDown(e: MouseEvent) {
      if (!ref.current?.contains(e.target as Node)) onCancel()
    }
    // capture 단계에서 먼저 받아 막음 → 보드 단축키(Esc = 변형선 나가기, 방향키 = 수 이동)가 같이 동작하지 않게
    function handleKeyDown(e: KeyboardEvent) {
      if (!['Escape', 'ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'].includes(e.key)) return
      e.preventDefault()
      e.stopPropagation()
      if (e.key === 'Escape') {
        onCancel()
        return
      }
      const step = e.key === 'ArrowDown' ? 1 : e.key === 'ArrowUp' ? -1 : 0
      const buttons = [...(ref.current?.querySelectorAll('button') ?? [])]
      const current = buttons.indexOf(document.activeElement as HTMLButtonElement)
      buttons[(current + step + buttons.length) % buttons.length]?.focus()
    }
    document.addEventListener('mousedown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown, true)
    return () => {
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown, true)
    }
  }, [onCancel])

  const isWhite = square[1] === '8'
  const file = square.charCodeAt(0) - 97 // a = 0
  const col = orientation === 'white' ? file : 7 - file
  // 도착 칸이 보드 위쪽이면 아래로, 아래쪽이면 위로 펼친다
  const atTop = isWhite === (orientation === 'white')

  return (
    <div
      ref={ref}
      role="dialog"
      aria-label="프로모션 기물 선택"
      onClick={onCancel}
      className="absolute inset-0 z-20 rounded-md bg-black/45"
    >
      <div
        className={`absolute flex w-[12.5%] flex-col overflow-hidden bg-board-light shadow-lg ${atTop ? 'top-0' : 'bottom-0'}`}
        style={{ left: `${col * 12.5}%` }}
      >
        {(atTop ? PIECES : [...PIECES].reverse()).map(({ piece, label }) => (
          <button
            key={piece}
            type="button"
            data-piece={piece}
            aria-label={label}
            onClick={(e) => {
              e.stopPropagation()
              onSelect(piece)
            }}
            className="aspect-square w-full outline-none transition hover:bg-board-dark focus-visible:bg-board-dark"
          >
            {defaultPieces[`${isWhite ? 'w' : 'b'}${piece.toUpperCase()}`]?.()}
          </button>
        ))}
      </div>
    </div>
  )
}
