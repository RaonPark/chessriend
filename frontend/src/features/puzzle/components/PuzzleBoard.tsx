import { useCallback, useMemo, useState, type CSSProperties } from 'react'
import { Chessboard } from 'react-chessboard'
import { buildMoveHintStyles, getLegalTargets } from '@/features/game/utils/moveHints'
import { PromotionPicker, type BoardArrow } from '@/features/game'
import type { SquarePair } from '../utils/puzzleSession'
import { CheckIcon, CrossIcon } from './PuzzleIcons'

/**
 * 칸 위 표시
 * - good: 정답 ✓ / bad: 틀린 수 ✗
 * - decent: 최선은 아니지만 괜찮은 수 (흰 바탕 ✓, 내 실수 퍼즐)
 * - mistake·blunder: 실전에서 둔 그 실수를 다시 둠 (? / ??, 내 실수 퍼즐)
 */
export interface SquareMarker {
  square: string
  type: 'good' | 'bad' | 'decent' | 'mistake' | 'blunder'
}

interface PuzzleBoardProps {
  fen: string
  orientation: 'white' | 'black'
  /** 내 차례라 수를 둘 수 있는지 */
  interactive: boolean
  /** 마지막으로 둔 수 (상대 실수·정답 수) */
  lastMove: SquarePair | null
  /** 방금 둔 틀린 수 */
  wrongMove: SquarePair | null
  /** 힌트로 알려줄 기물 칸 */
  hintSquare: string | null
  /** 방금 둔 수의 정답/오답 표시 */
  marker?: SquareMarker | null
  /** 보드 위 화살표 (분석 보드의 엔진 최선수) */
  arrows?: BoardArrow[]
  onMove: (from: string, to: string, promotion?: string) => void
}

// 마지막 수: 노랑, 틀린 수: 벽돌(loss), 힌트: 출발 칸 세이지(win) 테두리 — 보드 갈색 칸 위에서 구분되도록
const LAST_MOVE_STYLE: CSSProperties = { backgroundColor: 'rgba(245, 158, 11, 0.35)' }
const WRONG_MOVE_STYLE: CSSProperties = { backgroundColor: 'rgba(174, 81, 66, 0.55)' }
const HINT_STYLE: CSSProperties = { boxShadow: 'inset 0 0 0 4px rgba(72, 114, 97, 0.95)' }
const NO_ARROWS: BoardArrow[] = []

/**
 * 퍼즐 보드 — 클릭(기물 선택 → 칸 클릭)과 드래그로 둔다. 프로모션이면 기물을 고른 뒤에 `onMove`를 부른다.
 */
export function PuzzleBoard({ fen, orientation, interactive, lastMove, wrongMove, hintSquare, marker = null, arrows = NO_ARROWS, onMove }: PuzzleBoardProps) {
  // 선택은 선택 당시 FEN과 묶어서 보관 → 포지션이 바뀌면 자동 해제
  const [selection, setSelection] = useState<{ fen: string; square: string } | null>(null)
  const selectedSquare = interactive && selection?.fen === fen ? selection.square : null

  // 기물을 고르는 중인 프로모션 수 — 포지션이 바뀌거나 내 차례가 끝나면 자동 취소
  const [promotion, setPromotion] = useState<{ fen: string; from: string; to: string } | null>(null)
  const pendingPromotion = interactive && promotion?.fen === fen ? promotion : null
  const cancelPromotion = useCallback(() => setPromotion(null), [])

  const targets = useMemo(
    () => (selectedSquare ? getLegalTargets(fen, selectedSquare) : []),
    [fen, selectedSquare],
  )

  const squareStyles = useMemo(() => {
    const styles: Record<string, CSSProperties> = {}
    const highlight = wrongMove ?? lastMove
    if (highlight) {
      const style = wrongMove ? WRONG_MOVE_STYLE : LAST_MOVE_STYLE
      styles[highlight.from] = style
      styles[highlight.to] = style
    }
    if (hintSquare) styles[hintSquare] = { ...styles[hintSquare], ...HINT_STYLE }
    // 선택·이동 가능 칸 표시가 가장 위
    for (const [square, style] of Object.entries(buildMoveHintStyles(selectedSquare, targets))) {
      styles[square] = { ...styles[square], ...style }
    }
    return styles
  }, [lastMove, wrongMove, hintSquare, selectedSquare, targets])

  const selectSquare = useCallback(
    (square: string | null) => setSelection(square ? { fen, square } : null),
    [fen],
  )

  const handleSquareClick = useCallback(
    (square: string) => {
      if (!interactive) return
      const target = targets.find((t) => t.to === square)
      if (selectedSquare && target) {
        if (target.isPromotion) setPromotion({ fen, from: selectedSquare, to: square })
        else onMove(selectedSquare, square)
        selectSquare(null)
        return
      }
      if (square === selectedSquare) {
        selectSquare(null)
        return
      }
      selectSquare(getLegalTargets(fen, square).length > 0 ? square : null)
    },
    [interactive, targets, selectedSquare, onMove, selectSquare, fen],
  )

  return (
    <div className="relative aspect-square w-full" data-marker={marker ? `${marker.type}:${marker.square}` : undefined}>
      <Chessboard
        options={{
          position: fen,
          boardOrientation: orientation,
          allowDragging: interactive,
          allowDrawingArrows: false,
          arrows,
          boardStyle: {
            borderRadius: '8px',
            boxShadow: '0 4px 6px -1px rgba(0, 0, 0, 0.1)',
          },
          darkSquareStyle: { backgroundColor: '#b58863' },
          lightSquareStyle: { backgroundColor: '#f0d9b5' },
          squareStyles,
          // 기본 칸 렌더링(칸 스타일 + 기물)에 정답/오답 표시만 얹는다
          squareRenderer: ({ square, children }) => (
            <div style={{ width: '100%', height: '100%', position: 'relative', ...squareStyles[square] }}>
              {children}
              {marker?.square === square && <MarkerBadge type={marker.type} />}
            </div>
          ),
          onSquareClick: ({ square }) => handleSquareClick(square),
          onPieceDrag: ({ square }) => {
            if (interactive && square) selectSquare(square)
          },
          onPieceDrop: ({ sourceSquare, targetSquare }) => {
            selectSquare(null)
            if (!interactive || !sourceSquare || !targetSquare) return false
            const target = getLegalTargets(fen, sourceSquare).find((t) => t.to === targetSquare)
            if (!target) return false
            if (target.isPromotion) {
              setPromotion({ fen, from: sourceSquare, to: targetSquare })
              return false // 고르기 전까지 폰은 제자리
            }
            onMove(sourceSquare, targetSquare)
            return true
          },
        }}
      />
      {pendingPromotion && (
        <PromotionPicker
          square={pendingPromotion.to}
          orientation={orientation}
          onSelect={(piece) => {
            setPromotion(null)
            onMove(pendingPromotion.from, pendingPromotion.to, piece)
          }}
          onCancel={cancelPromotion}
        />
      )}
    </div>
  )
}

const MARKER_STYLE: Record<SquareMarker['type'], string> = {
  good: 'border-[1.5px] border-white bg-win text-white',
  bad: 'border-[1.5px] border-white bg-loss text-white',
  decent: 'border-2 border-win bg-white text-win',
  mistake: 'border-[1.5px] border-white bg-mistake text-white',
  blunder: 'border-[1.5px] border-white bg-blunder text-white',
}

function MarkerBadge({ type }: { type: SquareMarker['type'] }) {
  return (
    <span
      aria-hidden="true"
      className={`pointer-events-none absolute right-[4%] top-[4%] z-10 flex h-[34%] w-[34%] items-center justify-center rounded-full shadow-md ${MARKER_STYLE[type]}`}
    >
      {type === 'bad' ? (
        <CrossIcon className="h-[70%] w-[70%]" strokeWidth={3.5} />
      ) : type === 'mistake' || type === 'blunder' ? (
        <SymbolGlyph symbol={type === 'blunder' ? '??' : '?'} />
      ) : (
        <CheckIcon className="h-[70%] w-[70%]" strokeWidth={3.5} />
      )}
    </span>
  )
}

/** 기보 기호(? / ??) — 배지 크기에 맞춰 커지도록 SVG 글자로 */
function SymbolGlyph({ symbol }: { symbol: string }) {
  const double = symbol.length > 1
  return (
    <svg viewBox="0 0 24 24" className="h-full w-full">
      <text
        x="12"
        y={double ? 16.8 : 17.4}
        textAnchor="middle"
        fontSize={double ? 13 : 15}
        fontWeight={850}
        fontStyle="italic"
        letterSpacing={double ? -1 : 0}
        fill="currentColor"
      >
        {symbol}
      </text>
    </svg>
  )
}
