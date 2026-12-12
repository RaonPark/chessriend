import { useCallback, useEffect, useRef, useState } from 'react'
import { ContextMenu, type ContextMenuItem } from '@/shared/components/ContextMenu'
import { useBoardStore, selectHasUnsavedVariationMoves } from '../stores/boardStore'
import type { MoveClassification, VariationResponse } from '../types/game'
import { formatNumberedMove, variationMovePly } from '../utils/moveNumber'
import { INTERESTING_MARK, MOVE_SYMBOLS } from '../utils/moveSymbols'
import { formatSpent } from '../utils/clock'

export function MoveList() {
  const moves = useBoardStore((s) => s.mainlineMoves)
  const currentIndex = useBoardStore((s) => s.currentIndex)
  const goToMove = useBoardStore((s) => s.goToMove)
  const isInVariation = useBoardStore((s) => s.isInVariation)
  const variationMoves = useBoardStore((s) => s.variationMoves)
  const variationIndex = useBoardStore((s) => s.variationIndex)
  const variationStartIndex = useBoardStore((s) => s.variationStartIndex)
  const goToVariationMove = useBoardStore((s) => s.goToVariationMove)
  const exitVariation = useBoardStore((s) => s.exitVariation)
  const moveComments = useBoardStore((s) => s.moveComments)
  const savedVariations = useBoardStore((s) => s.savedVariations)
  const enterSavedVariation = useBoardStore((s) => s.enterSavedVariation)
  const deleteSavedVariation = useBoardStore((s) => s.deleteSavedVariation)
  const deleteCurrentVariation = useBoardStore((s) => s.deleteCurrentVariation)
  const saveCurrentVariation = useBoardStore((s) => s.saveCurrentVariation)
  const activeVariationIndex = useBoardStore((s) => s.activeVariationIndex)
  const hasUnsavedVariationMoves = useBoardStore(selectHasUnsavedVariationMoves)
  const classificationByMove = useBoardStore((s) => s.classificationByMove)
  const analysis = useBoardStore((s) => s.analysis)
  const interestingMoves = useBoardStore((s) => s.interestingMoves)
  const activeRef = useRef<HTMLButtonElement>(null)
  const currentVariationRef = useRef<HTMLDivElement>(null)

  // 변형선 우클릭 메뉴
  const [menu, setMenu] = useState<{ x: number; y: number; items: ContextMenuItem[] } | null>(null)
  const closeMenu = useCallback(() => setMenu(null), [])
  const openMenu = (e: React.MouseEvent, items: ContextMenuItem[]) => {
    e.preventDefault()
    setMenu({ x: e.clientX, y: e.clientY, items })
  }

  useEffect(() => {
    // 변형선의 갈라진 자리(첫 수 앞)면 변형선 상자가 보이게 — 상자는 분석이 있을 때만 있어, 없으면 갈라진 수 칸
    const atBranchPoint = isInVariation && variationIndex < 0
    const target = atBranchPoint ? (currentVariationRef.current ?? activeRef.current) : activeRef.current
    target?.scrollIntoView({ block: 'nearest' })
  }, [currentIndex, variationIndex, isInVariation])

  // mainline 수를 쌍으로 그룹핑
  const pairs: { number: number; white?: { san: string; index: number }; black?: { san: string; index: number } }[] = []

  for (let i = 0; i < moves.length; i++) {
    const move = moves[i]
    if (move.color === 'WHITE') {
      pairs.push({ number: move.number, white: { san: move.san, index: i } })
    } else {
      const last = pairs[pairs.length - 1]
      if (last && last.number === move.number) {
        last.black = { san: move.san, index: i }
      } else {
        pairs.push({ number: move.number, black: { san: move.san, index: i } })
      }
    }
  }

  // 변형선이 삽입될 위치 (분기 지점 바로 다음 row)
  const variationAfterPairIndex = isInVariation
    ? pairs.findIndex((p) =>
        (p.white?.index === variationStartIndex) || (p.black?.index === variationStartIndex)
      )
    : -1

  // 저장된 변형선을 시작 인덱스별로 그룹핑
  const savedVariationsByMove = new Map<number, { variation: VariationResponse; globalIndex: number }[]>()
  savedVariations.forEach((v, i) => {
    const existing = savedVariationsByMove.get(v.startMoveIndex) ?? []
    existing.push({ variation: v, globalIndex: i })
    savedVariationsByMove.set(v.startMoveIndex, existing)
  })

  return (
    <div className="flex flex-col overflow-hidden rounded-xl border border-amber-200 bg-white dark:border-gray-700 dark:bg-gray-800">
      <div className="max-h-96 overflow-y-auto">
        <div className="text-sm">
          {/* 헤더 */}
          <div className="sticky top-0 z-10 grid grid-cols-[2.5rem_1fr_1fr] border-b border-amber-100 bg-amber-50 dark:border-gray-700 dark:bg-gray-800">
            <div className="px-2 py-1.5 text-center text-xs font-medium text-amber-600 dark:text-amber-400">#</div>
            <div className="px-2 py-1.5 text-xs font-medium text-amber-600 dark:text-amber-400">백</div>
            <div className="px-2 py-1.5 text-xs font-medium text-amber-600 dark:text-amber-400">흑</div>
          </div>

          {pairs.map((pair, pairIdx) => {
            // 이 pair에 속하는 저장된 변형선
            const whiteVariations = pair.white ? (savedVariationsByMove.get(pair.white.index) ?? []) : []
            const blackVariations = pair.black ? (savedVariationsByMove.get(pair.black.index) ?? []) : []
            const pairSavedVariations = [...whiteVariations, ...blackVariations]

            return (
              <div key={pair.number}>
                {/* Mainline row */}
                <div className="grid grid-cols-[2.5rem_1fr_1fr]">
                  <div className="px-2 py-1 text-center text-xs text-amber-500 dark:text-gray-500">
                    {pair.number}.
                  </div>
                  <MoveCell
                    move={pair.white}
                    isActive={!isInVariation && pair.white?.index === currentIndex}
                    isBranchPoint={isInVariation && pair.white?.index === variationStartIndex}
                    isAtBranchPoint={variationIndex < 0}
                    hasComment={pair.white != null && String(pair.white.index) in moveComments}
                    classification={pair.white ? classificationByMove[pair.white.index] : undefined}
                    isInteresting={pair.white != null && interestingMoves.includes(pair.white.index)}
                    timeSpentMs={pair.white ? moves[pair.white.index].timeSpentMs : null}
                    goToMove={goToMove}
                    activeRef={activeRef}
                  />
                  <MoveCell
                    move={pair.black}
                    isActive={!isInVariation && pair.black?.index === currentIndex}
                    isBranchPoint={isInVariation && pair.black?.index === variationStartIndex}
                    isAtBranchPoint={variationIndex < 0}
                    hasComment={pair.black != null && String(pair.black.index) in moveComments}
                    classification={pair.black ? classificationByMove[pair.black.index] : undefined}
                    isInteresting={pair.black != null && interestingMoves.includes(pair.black.index)}
                    timeSpentMs={pair.black ? moves[pair.black.index].timeSpentMs : null}
                    goToMove={goToMove}
                    activeRef={activeRef}
                  />
                </div>

                {/* 저장된 변형선 (분기 지점 아래) — 분석 완료 후에만 표시 */}
                {analysis && !isInVariation && pairSavedVariations.length > 0 && (
                  <div className="border-y border-emerald-200 bg-emerald-50/50 px-2 py-1.5 dark:border-emerald-900 dark:bg-emerald-950/20">
                    {pairSavedVariations.map(({ variation, globalIndex }) => (
                      <SavedVariationLine
                        key={globalIndex}
                        variation={variation}
                        onEnter={(moveIndex) => enterSavedVariation(variation, globalIndex, moveIndex)}
                        onDelete={() => deleteSavedVariation(globalIndex)}
                        onContextMenu={(e) =>
                          openMenu(e, [
                            { label: '변형선 보기', onSelect: () => enterSavedVariation(variation, globalIndex) },
                            { label: '변형선 삭제', onSelect: () => deleteSavedVariation(globalIndex), danger: true },
                          ])
                        }
                      />
                    ))}
                  </div>
                )}

                {/* 현재 분석 중인 변형선 (인라인) — 분석 완료 후에만 표시 */}
                {analysis && pairIdx === variationAfterPairIndex && isInVariation && variationMoves.length > 0 && (
                  <div
                    ref={currentVariationRef}
                    data-testid="current-variation"
                    onContextMenu={(e) =>
                      openMenu(e, [{ label: '변형선 삭제', onSelect: deleteCurrentVariation, danger: true }])
                    }
                    className="border-y border-indigo-200 bg-indigo-50 px-2 py-2 dark:border-indigo-800 dark:bg-indigo-950/30"
                  >
                    <div className="mb-1.5 flex items-center justify-between">
                      <span className="text-[10px] font-medium text-indigo-500 dark:text-indigo-400">변형선</span>
                      <div className="flex gap-1">
                        {hasUnsavedVariationMoves && (
                          <button
                            onClick={() => saveCurrentVariation()}
                            className="rounded px-1.5 py-0.5 text-[10px] font-medium text-emerald-600 hover:bg-emerald-100 dark:text-emerald-400 dark:hover:bg-emerald-900/30"
                            title="변형선 저장"
                          >
                            저장
                          </button>
                        )}
                        <button
                          onClick={exitVariation}
                          className="rounded px-1.5 py-0.5 text-[10px] font-medium text-indigo-600 hover:bg-indigo-100 dark:text-indigo-400 dark:hover:bg-indigo-900/30"
                        >
                          복귀
                        </button>
                      </div>
                    </div>
                    <div className="flex flex-wrap gap-0.5">
                      {variationMoves.map((san, i) => {
                        const activeSaved = activeVariationIndex >= 0 ? savedVariations[activeVariationIndex] : undefined
                        const hasVarComment = Boolean(activeSaved?.moveComments?.[String(i)])
                        const isVarInteresting = activeSaved?.interestingMoves?.includes(i) ?? false
                        return (
                          <button
                            key={i}
                            ref={i === variationIndex ? activeRef : undefined}
                            onClick={() => goToVariationMove(i)}
                            className={`flex items-center gap-0.5 rounded px-1.5 py-0.5 text-xs transition ${
                              i === variationIndex
                                ? 'bg-indigo-200 font-semibold text-indigo-900 dark:bg-indigo-800 dark:text-indigo-100'
                                : 'text-indigo-700 hover:bg-indigo-100 dark:text-indigo-300 dark:hover:bg-indigo-900/30'
                            }`}
                          >
                            <span>{formatNumberedMove(variationMovePly(variationStartIndex, i), san)}</span>
                            {isVarInteresting && <InterestingSymbol />}
                            {hasVarComment && (
                              <span className="text-[10px] text-indigo-400 dark:text-indigo-500" title="메모 있음">&#9998;</span>
                            )}
                          </button>
                        )
                      })}
                    </div>
                  </div>
                )}
              </div>
            )
          })}
        </div>
      </div>

      {menu && <ContextMenu position={menu} items={menu.items} onClose={closeMenu} />}
    </div>
  )
}

const CLASSIFICATION_BG: Record<MoveClassification, string> = {
  brilliant: 'bg-cyan-100 dark:bg-cyan-900/30',
  only: 'bg-sky-100 dark:bg-sky-900/30',
  blunder: 'bg-red-100 dark:bg-red-900/30',
  mistake: 'bg-orange-100 dark:bg-orange-900/30',
  inaccuracy: 'bg-yellow-100 dark:bg-yellow-900/30',
}

/** 흥미로운 수(!?) 기호 — 엔진 분류 기호 뒤에 붙는다 */
function InterestingSymbol() {
  return (
    <span className={`text-[11px] font-bold ${INTERESTING_MARK.className}`} title={INTERESTING_MARK.label}>
      {INTERESTING_MARK.symbol}
    </span>
  )
}

function MoveCell({ move, isActive, isBranchPoint, isAtBranchPoint, hasComment, classification, isInteresting, timeSpentMs, goToMove, activeRef }: {
  move?: { san: string; index: number }
  isActive: boolean
  isBranchPoint: boolean
  /** 변형선 안에서 첫 수 앞(갈라진 장면)에 있는지 — 그때는 갈라진 수 칸이 보이도록 스크롤한다 */
  isAtBranchPoint: boolean
  hasComment: boolean
  classification?: MoveClassification
  isInteresting: boolean
  /** 이 수에 쓴 시간 (ms). 시계 정보가 없으면 null/undefined */
  timeSpentMs?: number | null
  goToMove: (index: number) => void
  activeRef: React.RefObject<HTMLButtonElement | null>
}) {
  if (!move) return <div />

  // 배경은 엔진 분류가 우선 (실수 표시가 가려지지 않게), 분류가 없을 때만 !? 색
  const markBg = classification ? CLASSIFICATION_BG[classification] : isInteresting ? INTERESTING_MARK.bgClassName : ''
  const classificationBg = !isActive && !isBranchPoint ? markBg : ''

  return (
    <button
      ref={isActive || (isBranchPoint && isAtBranchPoint) ? activeRef : undefined}
      onClick={() => goToMove(move.index)}
      className={`flex items-center gap-1 px-2 py-1 text-left text-sm transition ${classificationBg} ${
        isActive
          ? 'bg-amber-200 font-semibold text-amber-900 dark:bg-amber-800 dark:text-amber-100'
          : isBranchPoint
            ? 'bg-indigo-100 font-medium text-indigo-700 dark:bg-indigo-900/30 dark:text-indigo-300'
            : markBg
              ? 'text-gray-700 dark:text-gray-300'
              : 'text-gray-700 hover:bg-amber-50 dark:text-gray-300 dark:hover:bg-gray-700'
      }`}
    >
      <span>{move.san}</span>
      {classification && (
        <span
          className={`text-[11px] font-bold ${MOVE_SYMBOLS[classification].className}`}
          title={MOVE_SYMBOLS[classification].label}
        >
          {MOVE_SYMBOLS[classification].symbol}
        </span>
      )}
      {isInteresting && <InterestingSymbol />}
      {hasComment && (
        <span className="text-[10px] text-amber-500 dark:text-amber-600" title="메모 있음">&#9998;</span>
      )}
      {timeSpentMs != null && (
        <span className="ml-auto pl-1 text-[10px] font-normal tabular-nums text-gray-400 dark:text-gray-500" title="이 수에 쓴 시간">
          {formatSpent(timeSpentMs)}
        </span>
      )}
    </button>
  )
}

function SavedVariationLine({ variation, onEnter, onDelete, onContextMenu }: {
  variation: VariationResponse
  onEnter: (moveIndex: number) => void
  onDelete: () => void
  onContextMenu: (e: React.MouseEvent) => void
}) {
  return (
    <div className="group flex items-center gap-1 py-0.5" onContextMenu={onContextMenu}>
      {/* 수마다 버튼: 누른 수로 바로 진입 (보드·메모·화살표가 한 번에 바뀜) */}
      <div title="변형선 보기" className="flex flex-wrap gap-0.5 text-xs text-emerald-700 dark:text-emerald-400">
        {variation.moves.map((san, i) => {
          const label = formatNumberedMove(variationMovePly(variation.startMoveIndex, i), san)
          const hasMemo = Boolean(variation.moveComments?.[String(i)])
          const isInteresting = variation.interestingMoves?.includes(i) ?? false
          const extras = [isInteresting && INTERESTING_MARK.label, hasMemo && '메모 있음'].filter(Boolean).join(', ')
          return (
            <button
              key={i}
              type="button"
              onClick={() => onEnter(i)}
              aria-label={extras ? `${label} (${extras})` : label}
              className="inline-flex items-center gap-0.5 rounded px-1 py-0.5 hover:bg-emerald-100 hover:text-emerald-900 dark:hover:bg-emerald-900/30 dark:hover:text-emerald-300"
            >
              {label}
              {isInteresting && <InterestingSymbol />}
              {hasMemo && <span className="text-[10px] text-emerald-500">&#9998;</span>}
            </button>
          )
        })}
      </div>
      {variation.comment && (
        <span className="ml-1 text-[10px] text-emerald-500 dark:text-emerald-600">{variation.comment}</span>
      )}
      <button
        onClick={onDelete}
        className="ml-auto hidden rounded px-1 py-0.5 text-[10px] text-red-400 hover:bg-red-50 group-hover:block group-focus-within:block dark:text-red-500 dark:hover:bg-red-950/30"
        aria-label="변형선 삭제"
      >
        &#10005;
      </button>
    </div>
  )
}
