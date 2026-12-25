import { useEffect, useCallback, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { Icon } from '@/shared/components/Icon'
import { BTN_PRIMARY, BTN_SECONDARY } from '@/shared/styles/buttonStyles'
import { useBoardStore, selectCurrentArrows } from '../stores/boardStore'
import { useSettingsStore } from '@/features/settings'
import { useStockfish } from '../hooks/useStockfish'
import { useBatchAnalysis } from '../hooks/useBatchAnalysis'
import { analysisRunStatusOptions, useAnalysisRunStatus } from '../api/queries'
import { gameKeys } from '../api/queryKeys'
import { GameBoard } from './GameBoard'
import { MoveList } from './MoveList'
import { BoardControls } from './BoardControls'
import { ArrowHelp } from './ArrowHelp'
import { EvalBar } from './EvalBar'
import { EvalGraph } from './EvalGraph'
import { GameNicknameHeader } from './GameNote'
import { AnalysisProgress } from './AnalysisProgress'
import { CommentPanel } from './CommentPanel'
import { PuzzleLineSaveButton } from './PuzzleLineSaveButton'
import { PlayerBar } from './PlayerBar'
import { GameInfoPanel } from './GameInfoPanel'
import { summarizeAnalysis } from '../utils/analysisStats'
import { getPlayerBadge } from '../utils/outcome'
import { clockAt, sideToMove } from '../utils/clock'
import { playUciLine } from '../utils/lineParam'
import { evalGraphPoints } from '../utils/evalGraph'
import type { EvalResult } from '../utils/engineSearch'
import { openingFamilyOf } from '../utils/gameDisplay'
import { materialFromFen } from '../utils/material'
import type { AnalysisBlockReason, GameDetailResponse } from '../types/game'
import { LIVE_EVAL_MAX_DEPTH, LIVE_EVAL_MAX_MS } from '../constants'

interface GameViewerProps {
  game: GameDetailResponse
  /** 처음 보여줄 수 (0-based ply, 그 수를 둔 직후). 없으면 시작 포지션 */
  initialMoveIndex?: number
  /** initialMoveIndex 장면에서 변형선으로 넣을 UCI 수순 — 퍼즐 → 경기 보러 가기 (실전에서 놓친 정답) */
  initialLine?: string[]
  onSaveAnnotations?: () => void
  isSaving?: boolean
  onDelete: () => void
  isDeleting: boolean
}

type RightTab = 'moves' | 'info'

const RIGHT_TABS: { id: RightTab; label: string }[] = [
  { id: 'moves', label: '기보·메모' },
  { id: 'info', label: '경기 정보' },
]

const ANALYSIS_BLOCK_MESSAGES: Record<AnalysisBlockReason, string> = {
  CONCURRENT_LIMIT: '다른 게임을 분석하고 있습니다.',
}

type AnalysisSaveMessage = { kind: 'success' | 'error'; text: string }

export function GameViewer({ game, initialMoveIndex, initialLine, onSaveAnnotations, isSaving, onDelete, isDeleting }: GameViewerProps) {
  const { id: gameId, moves, annotations, ownerUsername } = game
  const blackName = game.black.name
  const [tab, setTab] = useState<RightTab>('moves')
  const loadMoves = useBoardStore((s) => s.loadMoves)
  const goToMove = useBoardStore((s) => s.goToMove)
  const loadAnnotations = useBoardStore((s) => s.loadAnnotations)
  const currentFen = useBoardStore((s) => s.currentFen)
  const currentIndex = useBoardStore((s) => s.currentIndex)
  const isInVariation = useBoardStore((s) => s.isInVariation)
  const annotationsDirty = useBoardStore((s) => s.annotationsDirty)

  const analysis = useBoardStore((s) => s.analysis)
  const setAnalysis = useBoardStore((s) => s.setAnalysis)
  const hasArrows = useBoardStore((s) => selectCurrentArrows(s).length > 0)
  const clearCurrentArrows = useBoardStore((s) => s.clearCurrentArrows)
  const openLine = useBoardStore((s) => s.openLine)
  const saveCurrentVariation = useBoardStore((s) => s.saveCurrentVariation)
  const variationMoves = useBoardStore((s) => s.variationMoves)
  const variationStartIndex = useBoardStore((s) => s.variationStartIndex)
  const activeVariationIndex = useBoardStore((s) => s.activeVariationIndex)
  const lineStartFen = useBoardStore((s) => (initialMoveIndex != null ? s.mainlineFens[initialMoveIndex + 1] : undefined))
  const showBestMoveArrow = useSettingsStore((s) => s.showBestMoveArrow)
  const showMoveFeedback = useSettingsStore((s) => s.showMoveFeedback)

  // owner가 흑 플레이어일 때만 흑 시점. owner가 없거나(PGN 등) 백이면 백 시점 고정.
  const orientation = ownerUsername && ownerUsername.toLowerCase() === blackName.toLowerCase() ? 'black' : 'white'

  const { isReady, evaluation, isEvaluating, evaluationFen, evaluate } = useStockfish({
    maxDepth: LIVE_EVAL_MAX_DEPTH,
    maxTimeMs: LIVE_EVAL_MAX_MS,
    pauseWhenHidden: true,
  })
  const batch = useBatchAnalysis()
  const queryClient = useQueryClient()
  const [analysisSaveMessage, setAnalysisSaveMessage] = useState<AnalysisSaveMessage | null>(null)

  // 메인라인의 이미 분석된 수에는 저장된 evalAfter가 있다. 시작 포지션(-1)과 변형선에는 없다.
  const savedEvaluation = useMemo<EvalResult | null>(() => {
    if (isInVariation || currentIndex < 0 || !analysis) return null
    const ev = analysis.evaluations[currentIndex]
    if (!ev) return null
    const after = ev.evalAfter
    // mate=0은 부호가 사라지므로 mainline index로 차례를 추정 (짝수 i: 백이 둠 → 흑 차례 → mate=0이면 백 승)
    const mateWinner: 'white' | 'black' | null =
      after.mate === 0 ? (currentIndex % 2 === 0 ? 'white' : 'black') : null
    return { cp: after.cp, mate: after.mate, mateWinner, depth: analysis.depth, bestMove: null }
  }, [isInVariation, currentIndex, analysis])

  // 장면이 막 바뀌어 아직 이전 장면의 값이면 쓰지 않는다
  const liveEvaluation = evaluationFen === currentFen ? evaluation : null
  // 저장된 평가로 시작해 실시간 탐색이 그보다 깊어지면 넘어간다. 수 분류·그래프·메모 칸의 평가는 저장된 분석을 그대로 쓴다
  const displayEvaluation =
    savedEvaluation && (!liveEvaluation || liveEvaluation.depth <= savedEvaluation.depth) ? savedEvaluation : liveEvaluation

  // 저장 메시지 3초 후 자동 해제
  useEffect(() => {
    if (!analysisSaveMessage) return
    const t = setTimeout(() => setAnalysisSaveMessage(null), 3000)
    return () => clearTimeout(t)
  }, [analysisSaveMessage])

  // 스토어는 첫 렌더 뒤에 채워지므로, 이미 분석한 게임인지는 받은 데이터로도 본다
  const needsAnalysis = !analysis && !annotations?.analysis && !batch.isAnalyzing
  const { data: runStatus } = useAnalysisRunStatus(gameId, { enabled: needsAnalysis })
  // 상태를 아직 모르거나 못 받았으면 막지 않는다 — 한도는 서버가 다시 확인한다
  const blockedBy = runStatus?.blockedBy ?? null

  const { startAnalysis } = batch
  const handleStartAnalysis = useCallback(() => {
    startAnalysis(gameId, {
      // 백엔드 분석 완료(SSE complete) 시 스토어 반영 + 캐시 무효화.
      // 저장은 백엔드가 분석 도중 수행하므로 프론트는 결과만 반영한다.
      // 목록(분석 요약)·오프닝 머리판(cp loss 평균)도 이 분석을 담으므로 함께 무효화한다 — 안 하면 staleTime 동안 미분석으로 보인다.
      onComplete: (result) => {
        setAnalysis(result)
        queryClient.invalidateQueries({ queryKey: gameKeys.detail(gameId) })
        queryClient.invalidateQueries({ queryKey: gameKeys.lists() })
        queryClient.invalidateQueries({ queryKey: gameKeys.openings() })
        setAnalysisSaveMessage({ kind: 'success', text: '분석이 저장되었습니다.' })
      },
      onError: async (message) => {
        // EventSource는 429(한도 초과)를 읽지 못한다 — 상태를 다시 받아 한도 때문이면 「게임 분석」 줄의 문구로 알린다
        const status = await queryClient.fetchQuery(analysisRunStatusOptions(gameId)).catch(() => null)
        if (!status?.blockedBy) setAnalysisSaveMessage({ kind: 'error', text: message })
      },
    })
  }, [gameId, startAnalysis, setAnalysis, queryClient])

  useEffect(() => {
    loadMoves(moves)
    if (initialMoveIndex != null) goToMove(initialMoveIndex)
  }, [moves, loadMoves, initialMoveIndex, goToMove])

  // dirty 상태가 아닐 때만 서버 annotations를 로드 (refetch로 인한 유실 방지)
  useEffect(() => {
    if (!annotationsDirty) {
      loadAnnotations(annotations)
    }
  }, [annotations, loadAnnotations, annotationsDirty])

  // 퍼즐 → 경기 보러 가기: 실전에서 놓친 정답 수순을 변형선으로 연다.
  // 저장된 변형선을 찾아야 해서 위 두 effect(기보·메모 로드) 뒤에 둔다. 기보를 다시 불러오면 변형선이 지워지므로 함께 다시 연다
  useEffect(() => {
    if (initialMoveIndex == null || !initialLine?.length) return
    openLine(initialMoveIndex, initialLine)
  }, [moves, initialMoveIndex, initialLine, openLine])

  // 넣어 둔 정답 수순이 아직 저장 전 변형선으로 남아 있는 동안 저장 버튼을 둔다 (저장하거나 변형선을 나가면 사라짐)
  const puzzleLineSans = useMemo(
    () => (lineStartFen && initialLine ? playUciLine(lineStartFen, initialLine).sans : []),
    [lineStartFen, initialLine],
  )
  const showLineSave =
    puzzleLineSans.length > 0 &&
    isInVariation &&
    activeVariationIndex < 0 &&
    variationStartIndex === initialMoveIndex &&
    puzzleLineSans.every((san, i) => variationMoves[i] === san)

  function handleSaveLine() {
    saveCurrentVariation()
    onSaveAnnotations?.()
  }

  // 장면이 바뀔 때마다 실시간 평가를 새로 시작한다
  useEffect(() => {
    if (currentFen) evaluate(currentFen)
  }, [currentFen, evaluate])

  const bestMove = showBestMoveArrow ? (liveEvaluation?.bestMove ?? null) : null

  // Ctrl+S로 저장
  const handleKeyDown = useCallback((e: KeyboardEvent) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 's') {
      e.preventDefault()
      if (annotationsDirty && onSaveAnnotations) {
        onSaveAnnotations()
      }
    }
  }, [annotationsDirty, onSaveAnnotations])

  useEffect(() => {
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [handleKeyDown])

  const stats = useMemo(() => (analysis ? summarizeAnalysis(analysis, moves) : null), [analysis, moves])
  const graphPoints = useMemo(() => (analysis ? evalGraphPoints(analysis, moves) : []), [analysis, moves])
  // 잡은 기물은 지금 보드(변형선 포함)의 기물 배치에서 센다
  const material = useMemo(() => materialFromFen(currentFen), [currentFen])
  // 보드 방향 기준: 아래 = 내 시점 색, 위 = 상대
  const topColor = orientation === 'white' ? 'black' : 'white'
  const playerBar = (color: 'white' | 'black') => (
    <PlayerBar
      color={color}
      name={game[color].name}
      rating={game[color].rating}
      badge={getPlayerBadge(game, color)}
      stats={stats?.[color] ?? null}
      // 변형선에서는 분기 지점(currentIndex)의 시계를 보여주되, 실제 대국 흐름이 아니므로 차례 강조는 끈다
      clockMs={clockAt(moves, currentIndex, color, game.initialClockMs)}
      isToMove={!isInVariation && sideToMove(currentIndex) === color}
      material={material[color]}
    />
  )

  const toolButton = `${BTN_SECONDARY} h-7 whitespace-nowrap !px-2.5 !py-0 !text-[12px]`

  return (
    // 배치·보드 크기 계산은 index.css의 .review-* (시안 docs/mockups/review-ui.html A안)
    <div className="review-shell">
      <div className="review-layout">
        {/* 왼쪽: 평가 막대 + 보드 — 한 변이 --board */}
        <div className="flex gap-2">
          <div className="h-[var(--board)] shrink-0">
            <EvalBar evaluation={displayEvaluation} isEvaluating={isEvaluating} orientation={orientation} />
          </div>
          <div className="w-[var(--board)] shrink-0">
            <GameBoard orientation={orientation} bestMove={bestMove} showMoveFeedback={showMoveFeedback} />
          </div>
        </div>

        {/* 오른쪽 패널: 머리(목록·이름·탭) → 대국자 → 탭 내용 → 수 이동 */}
        <section className="review-panel flex min-w-0 flex-col overflow-hidden rounded-lg bg-white ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800">
          <div className="flex h-12 shrink-0 items-center gap-2 border-b border-stone-200 px-2.5 dark:border-stone-800">
            <Link
              to="/games"
              className="inline-flex h-8 shrink-0 items-center gap-0.5 rounded-md pl-1 pr-2 text-[13px] font-semibold text-brand hover:bg-stone-100 dark:text-brand-dark dark:hover:bg-white/[0.06]"
            >
              <Icon name="chevronLeft" />
              게임 목록
            </Link>
            <div className="min-w-0 flex-1">
              {game.nickname ? (
                <GameNicknameHeader nickname={game.nickname} />
              ) : (
                // 오프닝은 대분류만 (Italian Game: Fried Liver Attack → Italian Game) — 전체 이름은 경기 정보 탭에 있다. 탭 쪽(오른쪽)에 붙인다
                game.opening && (
                  <p className="truncate text-right text-[13px] text-stone-500 dark:text-stone-400" title={game.opening.name}>
                    {openingFamilyOf(game.opening.name)}
                  </p>
                )
              )}
            </div>
            <div role="tablist" aria-label="게임 패널" className="flex shrink-0 gap-0.5 rounded-md bg-stone-100 p-0.5 dark:bg-white/[0.06]">
              {RIGHT_TABS.map(({ id, label }) => (
                <button
                  key={id}
                  type="button"
                  role="tab"
                  id={`game-tab-${id}`}
                  aria-selected={tab === id}
                  aria-controls={`game-tabpanel-${id}`}
                  onClick={() => setTab(id)}
                  className={`h-7 rounded-[5px] px-2.5 text-[12px] transition ${
                    tab === id
                      ? 'bg-white font-bold text-stone-900 shadow-sm dark:bg-stone-700 dark:text-white'
                      : 'text-stone-600 hover:text-stone-900 dark:text-stone-300 dark:hover:text-white'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {/* 대국자 — 보드 방향과 같이 위가 상대, 아래가 내 시점 색 */}
          <div className="shrink-0 divide-y divide-stone-100 border-b border-stone-200 dark:divide-stone-800/70 dark:border-stone-800">
            {playerBar(topColor)}
            {playerBar(orientation)}
          </div>

          <div
            role="tabpanel"
            id={`game-tabpanel-${tab}`}
            aria-labelledby={`game-tab-${tab}`}
            className="flex min-h-0 flex-1 flex-col"
          >
            {tab === 'moves' ? (
              <>
                {/* 평가 그래프 / 분석 진행 / 분석 시작 */}
                <div className="shrink-0 border-b border-stone-200 dark:border-stone-800">
                  {batch.isAnalyzing ? (
                    <AnalysisProgress current={batch.progress.current} total={batch.progress.total} onCancel={batch.cancelAnalysis} />
                  ) : analysis ? (
                    <div className="px-3.5 py-2.5">
                      <EvalGraph
                        points={graphPoints}
                        totalMoves={moves.length}
                        currentIndex={currentIndex}
                        onSelect={goToMove}
                      />
                    </div>
                  ) : (
                    <div className="flex items-center gap-3 px-3.5 py-3">
                      {blockedBy ? (
                        <p role="status" className="text-[13px] text-stone-700 dark:text-stone-200">
                          {ANALYSIS_BLOCK_MESSAGES[blockedBy]}
                        </p>
                      ) : (
                        <p className="text-[12px] leading-5 text-stone-500 dark:text-stone-400">
                          분석하면 수 분류와 평가 그래프가 생기고 수마다 메모를 쓸 수 있습니다.
                        </p>
                      )}
                      <button
                        type="button"
                        onClick={handleStartAnalysis}
                        disabled={!isReady || blockedBy !== null}
                        className={`${BTN_PRIMARY} ml-auto h-9 shrink-0 whitespace-nowrap !py-0`}
                      >
                        게임 분석
                      </button>
                    </div>
                  )}
                </div>

                {/* 도구 줄: 공간이 모자라면 버튼들이 다음 줄로 넘어감 */}
                <div className="flex min-h-9 shrink-0 flex-wrap items-center gap-x-3 gap-y-1 border-b border-stone-200 px-3.5 py-1 dark:border-stone-800">
                  <span className="whitespace-nowrap text-[12px] tabular-nums text-stone-500 dark:text-stone-400">
                    {isReady ? `Stockfish · depth ${displayEvaluation?.depth ?? '-'}` : 'Stockfish 로딩 중...'}
                  </span>
                  {isInVariation && (
                    <span className="whitespace-nowrap rounded-full bg-indigo-100 px-2 py-0.5 text-[11px] font-bold text-indigo-700 dark:bg-indigo-900/40 dark:text-indigo-300">
                      분석 모드
                    </span>
                  )}
                  <div className="ml-auto flex flex-wrap items-center justify-end gap-x-2 gap-y-1">
                    {hasArrows && (
                      <button type="button" onClick={clearCurrentArrows} className={toolButton}>
                        화살표 지우기
                      </button>
                    )}
                    {annotationsDirty && onSaveAnnotations && (
                      <button
                        type="button"
                        onClick={onSaveAnnotations}
                        disabled={isSaving}
                        className={`${BTN_PRIMARY} h-7 whitespace-nowrap !px-2.5 !py-0 !text-[12px]`}
                      >
                        {isSaving ? '저장 중...' : '저장 (Ctrl+S)'}
                      </button>
                    )}
                    {analysis && <ArrowHelp showBestMove={Boolean(bestMove)} />}
                  </div>
                </div>

                {showLineSave && (
                  <div className="shrink-0 border-b border-stone-200 p-2.5 dark:border-stone-800">
                    <PuzzleLineSaveButton onSave={handleSaveLine} isSaving={Boolean(isSaving)} />
                  </div>
                )}

                {/* 분석 저장 결과 인라인 배너 */}
                {analysisSaveMessage && (
                  <div
                    role="status"
                    className={`shrink-0 border-b border-stone-200 px-3.5 py-2 text-[12px] font-semibold dark:border-stone-800 ${
                      analysisSaveMessage.kind === 'success'
                        ? 'bg-win/[0.07] text-win dark:text-win-dark'
                        : 'bg-loss/[0.07] text-loss dark:text-loss-dark'
                    }`}
                  >
                    {analysisSaveMessage.text}
                  </div>
                )}

                <MoveList />
                <CommentPanel onPersist={onSaveAnnotations} isPersisting={isSaving} />
              </>
            ) : (
              <div className="min-h-0 flex-1 overflow-y-auto p-3 [scrollbar-width:thin]">
                <GameInfoPanel game={game} analysis={analysis} onDelete={onDelete} isDeleting={isDeleting} />
              </div>
            )}
          </div>

          <BoardControls />
        </section>
      </div>
    </div>
  )
}
