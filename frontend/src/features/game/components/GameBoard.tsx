import { useCallback, useMemo, useState, type CSSProperties } from 'react'
import { Chessboard } from 'react-chessboard'
import { useBoardStore, selectCurrentArrows } from '../stores/boardStore'
import { buildMoveHintStyles, getLegalTargets } from '../utils/moveHints'
import { arrowColorFor, bestMoveArrow, dedupeArrows } from '../utils/arrows'
import { lastMoveSquares } from '../utils/lastMove'
import { MOVE_SYMBOLS } from '../utils/moveSymbols'
import type { BoardArrow, MoveClassification } from '../types/game'
import { PromotionPicker } from './PromotionPicker'

interface GameBoardProps {
  orientation?: 'white' | 'black'
  /** 엔진 최선수 (UCI). 있으면 파란 화살표로 표시 */
  bestMove?: string | null
  /** 방금 둔 메인라인 수의 도착 칸에 분류 기호 배지를 붙일지 (설정의 수 피드백) */
  showMoveFeedback?: boolean
}

// 방금 둔 수의 출발·도착 칸 — backgroundImage 레이어라 칸 색 위에 겹친다 (moveHints.ts 주석 참고)
const LAST_MOVE_TINT = 'rgba(245, 158, 11, 0.35)'
const LAST_MOVE_STYLE: CSSProperties = { backgroundImage: `linear-gradient(${LAST_MOVE_TINT}, ${LAST_MOVE_TINT})` }

export function GameBoard({ orientation = 'white', bestMove = null, showMoveFeedback = false }: GameBoardProps) {
  const currentFen = useBoardStore((s) => s.currentFen)
  const makeMove = useBoardStore((s) => s.makeMove)
  const savedArrows = useBoardStore(selectCurrentArrows)
  const toggleArrow = useBoardStore((s) => s.toggleArrow)
  const canDrawArrows = useBoardStore((s) => s.analysis !== null)
  const isInVariation = useBoardStore((s) => s.isInVariation)
  const currentIndex = useBoardStore((s) => s.currentIndex)
  const variationIndex = useBoardStore((s) => s.variationIndex)
  const mainlineFens = useBoardStore((s) => s.mainlineFens)
  const mainlineMoves = useBoardStore((s) => s.mainlineMoves)
  const variationFens = useBoardStore((s) => s.variationFens)
  const variationMoves = useBoardStore((s) => s.variationMoves)
  // 수 피드백은 엔진이 분류한 메인라인 수에만 (변형선 수는 분류가 없다)
  const feedback = useBoardStore((s) => (s.isInVariation ? undefined : s.classificationByMove[s.currentIndex]))

  // 방금 둔 수: 변형선 안이면 변형선의 수, 갈라진 자리(variationIndex -1)나 메인라인이면 메인라인의 수
  const lastMove = useMemo(
    () =>
      isInVariation && variationIndex >= 0
        ? lastMoveSquares(variationFens[variationIndex], variationMoves[variationIndex])
        : lastMoveSquares(mainlineFens[currentIndex], mainlineMoves[currentIndex]?.san),
    [isInVariation, variationIndex, variationFens, variationMoves, mainlineFens, mainlineMoves, currentIndex],
  )

  // 선택은 선택 당시 FEN과 묶어서 보관 → 포지션이 바뀌면(수 이동/네비게이션) 자동 해제
  const [selection, setSelection] = useState<{ fen: string; square: string } | null>(null)
  const selectedSquare = selection?.fen === currentFen ? selection.square : null

  // 기물을 고르는 중인 프로모션 수 — 선택과 같은 방식으로 포지션이 바뀌면 자동 취소
  const [promotion, setPromotion] = useState<{ fen: string; from: string; to: string } | null>(null)
  const pendingPromotion = promotion?.fen === currentFen ? promotion : null
  const cancelPromotion = useCallback(() => setPromotion(null), [])

  // 우클릭 드래그 중인 화살표 (미리보기)
  const [drawing, setDrawing] = useState<{ fen: string; start: string; over: string; color: string } | null>(null)
  const activeDrawing = drawing?.fen === currentFen ? drawing : null

  const targets = useMemo(
    () => (selectedSquare ? getLegalTargets(currentFen, selectedSquare) : []),
    [currentFen, selectedSquare],
  )
  const squareStyles = useMemo(
    () => ({
      ...(lastMove ? { [lastMove.from]: LAST_MOVE_STYLE, [lastMove.to]: LAST_MOVE_STYLE } : {}),
      ...buildMoveHintStyles(selectedSquare, targets),
    }),
    [lastMove, selectedSquare, targets],
  )

  const arrows = useMemo(() => {
    const list: BoardArrow[] = []
    const engine = bestMoveArrow(currentFen, bestMove)
    if (engine) list.push(engine)
    list.push(...savedArrows)
    if (activeDrawing && activeDrawing.start !== activeDrawing.over) {
      list.push({ startSquare: activeDrawing.start, endSquare: activeDrawing.over, color: activeDrawing.color })
    }
    // 우선순위: 그리는 중 > 저장된 화살표 > 엔진 최선수
    return dedupeArrows(list)
  }, [currentFen, bestMove, savedArrows, activeDrawing])

  const selectSquare = useCallback(
    (square: string | null) => setSelection(square ? { fen: currentFen, square } : null),
    [currentFen],
  )

  const handlePieceDrop = useCallback(
    (sourceSquare: string, targetSquare: string) => {
      if (getLegalTargets(currentFen, sourceSquare).find((t) => t.to === targetSquare)?.isPromotion) {
        setPromotion({ fen: currentFen, from: sourceSquare, to: targetSquare })
        return false // 고르기 전까지 폰은 제자리
      }
      return makeMove(sourceSquare, targetSquare)
    },
    [makeMove, currentFen],
  )

  // 클릭으로 두기: 기물 선택 → 표시된 칸 클릭
  const handleSquareClick = useCallback(
    (square: string) => {
      const target = targets.find((t) => t.to === square)
      if (selectedSquare && target) {
        if (target.isPromotion) setPromotion({ fen: currentFen, from: selectedSquare, to: square })
        else makeMove(selectedSquare, square)
        selectSquare(null)
        return
      }
      if (square === selectedSquare) {
        selectSquare(null)
        return
      }
      // 둘 수 있는 수가 있는 기물만 선택 (상대 기물/빈 칸 클릭 시 선택 해제)
      selectSquare(getLegalTargets(currentFen, square).length > 0 ? square : null)
    },
    [targets, selectedSquare, makeMove, selectSquare, currentFen],
  )

  // 화살표: 우클릭 드래그 (Shift = 초록, Ctrl/Cmd = 빨강)
  // 라이브러리 내장 화살표는 포지션이 바뀌면 지워지고 저장 연동이 어려워 직접 처리한다.
  const handleSquareMouseDown = useCallback(
    (square: string, e: React.MouseEvent) => {
      if (e.button !== 2 || !canDrawArrows) return
      setDrawing({ fen: currentFen, start: square, over: square, color: arrowColorFor(e) })
    },
    [canDrawArrows, currentFen],
  )

  const handleSquareMouseUp = useCallback(
    (square: string, e: React.MouseEvent) => {
      if (e.button !== 2 || !activeDrawing) return
      setDrawing(null)
      if (activeDrawing.start === square) return
      toggleArrow({ startSquare: activeDrawing.start, endSquare: square, color: arrowColorFor(e) })
    },
    [activeDrawing, toggleArrow],
  )

  return (
    <div className="relative aspect-square w-full [container-type:inline-size]" onMouseLeave={() => setDrawing(null)}>
        <Chessboard
          options={{
            position: currentFen,
            boardOrientation: orientation,
            allowDragging: true,
            allowDrawingArrows: false,
            arrows,
            boardStyle: {
              borderRadius: '6px',
              boxShadow: '0 1px 2px rgba(0, 0, 0, 0.08)',
            },
            darkSquareStyle: { backgroundColor: '#b58863' },
            lightSquareStyle: { backgroundColor: '#f0d9b5' },
            squareStyles,
            onSquareClick: ({ square }) => handleSquareClick(square),
            onSquareMouseDown: ({ square }, e) => handleSquareMouseDown(square, e),
            onSquareMouseUp: ({ square }, e) => handleSquareMouseUp(square, e),
            onMouseOverSquare: ({ square }) => {
              if (activeDrawing && activeDrawing.over !== square) setDrawing({ ...activeDrawing, over: square })
            },
            onPieceDrag: ({ square }) => {
              if (square) selectSquare(square)
            },
            onPieceDrop: ({ sourceSquare, targetSquare }) => {
              selectSquare(null)
              if (!sourceSquare || !targetSquare) return false
              return handlePieceDrop(sourceSquare, targetSquare)
            },
          }}
        />
      {showMoveFeedback && feedback && lastMove && (
        <MoveFeedbackBadge square={lastMove.to} classification={feedback} orientation={orientation} />
      )}
      {pendingPromotion && (
        <PromotionPicker
          square={pendingPromotion.to}
          orientation={orientation}
          onSelect={(piece) => {
            setPromotion(null)
            makeMove(pendingPromotion.from, pendingPromotion.to, piece)
          }}
          onCancel={cancelPromotion}
        />
      )}
    </div>
  )
}

/** 수 피드백 배지 — 도착 칸의 오른쪽 위 모서리에 걸친다. 보드 조작을 막지 않게 pointer-events 없음 */
function MoveFeedbackBadge({ square, classification, orientation }: {
  square: string
  classification: MoveClassification
  orientation: 'white' | 'black'
}) {
  const file = square.charCodeAt(0) - 97 // a = 0
  const rank = Number(square[1]) // 1~8
  const col = orientation === 'white' ? file : 7 - file
  const row = orientation === 'white' ? 8 - rank : rank - 1
  const { symbol, koLabel, badgeClassName } = MOVE_SYMBOLS[classification]
  return (
    <span
      data-testid="move-feedback"
      data-square={square}
      role="img"
      aria-label={`${koLabel} (${symbol})`}
      title={koLabel}
      className={`pointer-events-none absolute z-10 flex aspect-square w-[5%] -translate-x-[62%] -translate-y-[38%] items-center justify-center rounded-full text-[clamp(10px,2.7cqw,19px)] font-extrabold italic leading-none tracking-tighter text-white shadow-md ${badgeClassName}`}
      style={{ left: `${(col + 1) * 12.5}%`, top: `${row * 12.5}%` }}
    >
      {symbol}
    </span>
  )
}
