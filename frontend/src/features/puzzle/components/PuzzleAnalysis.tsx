import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { Chess } from 'chess.js'
import { EvalBar, bestMoveArrow, formatNumberedMove } from '@/features/game'
import { useSettingsStore } from '@/features/settings'
import { PuzzleBoard } from './PuzzleBoard'
import { PuzzleAnalysisMoveList } from './PuzzleAnalysisMoveList'
import { BoardIcon, CrossIcon, FirstIcon, ForwardIcon, LastIcon, NextIcon, PrevIcon } from './PuzzleIcons'
import { usePuzzleEngine } from '../hooks/usePuzzleEngine'
import {
  buildAnalysisRows,
  createAnalysisLine,
  goToEnd,
  goToStart,
  mainlineFens,
  nextPlyAt,
  playMove,
  positionAt,
  selectCursor,
  stepCursor,
  type AnalysisLine,
} from '../utils/analysisLine'
import { formatScore } from '../utils/puzzleFormat'
import { puzzleGamePath } from '../utils/gameLink'
import { PUZZLE_PRIMARY_BUTTON, PUZZLE_SECONDARY_BUTTON } from '../constants'
import type { Puzzle } from '../types/puzzle'

const NAV_BUTTON =
  'flex h-9 items-center justify-center rounded-lg border border-amber-200 bg-white text-amber-800 transition hover:bg-amber-100 disabled:cursor-not-allowed disabled:opacity-40 dark:border-gray-700 dark:bg-gray-800 dark:text-amber-300 dark:hover:bg-gray-700'

interface PuzzleAnalysisProps {
  puzzle: Puzzle
  onExit: () => void
  onNext: () => void
}

/**
 * 퍼즐을 푼 뒤 분석 보드 — 퍼즐 수순(상대 실수 + 정답)을 브라우저 Stockfish로 차례로 평가하고,
 * 보드에서 양쪽 수를 자유롭게 두며 이어서 분석한다. 최선수 화살표는 설정을 따른다.
 */
export function PuzzleAnalysis({ puzzle, onExit, onNext }: PuzzleAnalysisProps) {
  const [line, setLine] = useState<AnalysisLine>(() => createAnalysisLine(puzzle.fen, puzzle.solution))
  const showBestMoveArrow = useSettingsStore((s) => s.showBestMoveArrow)

  const mistakePly = puzzle.moveIndex - 1
  const { fen, lastMove } = positionAt(line)
  const engine = usePuzzleEngine(mainlineFens(line), fen)
  const rows = useMemo(() => buildAnalysisRows(line, puzzle.lastMoveSan, mistakePly), [line, puzzle.lastMoveSan, mistakePly])

  const bestMove = engine.current?.bestMove ?? null
  const bestSan = useMemo(() => {
    if (!bestMove) return null
    try {
      const move = new Chess(fen).move({ from: bestMove.slice(0, 2), to: bestMove.slice(2, 4), promotion: bestMove[4] })
      return formatNumberedMove(nextPlyAt(line, mistakePly), move.san)
    } catch {
      return null // 장면이 막 바뀌어 이전 장면의 최선수가 남은 경우
    }
  }, [bestMove, fen, line, mistakePly])
  const arrow = showBestMoveArrow ? bestMoveArrow(fen, bestMove) : null

  // ←/→ 로 수 넘기기
  useEffect(() => {
    function onKeyDown(e: KeyboardEvent) {
      if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return
      const target = e.target as HTMLElement | null
      if (target?.closest('input, textarea, [contenteditable="true"], [role="dialog"]')) return
      e.preventDefault()
      setLine((l) => stepCursor(l, e.key === 'ArrowLeft' ? -1 : 1))
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [])

  const { done, total } = engine.lineProgress
  const status = !engine.isReady
    ? 'Stockfish 로딩 중...'
    : done < total
      ? `퍼즐 수순 분석 중 ${done}/${total}`
      : `Stockfish · depth ${engine.current?.depth ?? '-'}`
  const atStart = line.cursor.line === 'main' && line.cursor.index < 0
  const atEnd = stepCursor(line, 1) === line

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,640px)_340px] lg:justify-center">
      <div className="mx-auto w-full max-w-[640px] space-y-2">
        <div className="flex gap-2">
          <div className="hidden shrink-0 sm:block">
            <EvalBar evaluation={engine.current} isEvaluating={engine.isEvaluatingCurrent} orientation={puzzle.color === 'WHITE' ? 'white' : 'black'} />
          </div>
          <div className="min-w-0 flex-1">
            <PuzzleBoard
              fen={fen}
              orientation={puzzle.color === 'WHITE' ? 'white' : 'black'}
              interactive
              lastMove={lastMove}
              wrongMove={null}
              hintSquare={null}
              arrows={arrow ? [arrow] : undefined}
              onMove={(from, to, promotion) => setLine((l) => playMove(l, from, to, promotion) ?? l)}
            />
          </div>
        </div>
        <div className="grid grid-cols-4 gap-1.5 sm:pl-9">
          <button type="button" aria-label="처음으로" onClick={() => setLine(goToStart)} disabled={atStart} className={NAV_BUTTON}>
            <FirstIcon />
          </button>
          <button type="button" aria-label="이전 수" onClick={() => setLine((l) => stepCursor(l, -1))} disabled={atStart} className={NAV_BUTTON}>
            <PrevIcon />
          </button>
          <button type="button" aria-label="다음 수" onClick={() => setLine((l) => stepCursor(l, 1))} disabled={atEnd} className={NAV_BUTTON}>
            <ForwardIcon />
          </button>
          <button type="button" aria-label="끝으로" onClick={() => setLine(goToEnd)} disabled={atEnd} className={NAV_BUTTON}>
            <LastIcon />
          </button>
        </div>
      </div>

      <div className="relative">
        <aside
          aria-label="퍼즐 분석 패널"
          className="flex flex-col rounded-xl border border-amber-200 bg-white shadow-sm lg:absolute lg:inset-0 dark:border-gray-700 dark:bg-gray-800"
        >
          <div className="flex h-11 items-center justify-between gap-3 border-b border-amber-100 px-4 dark:border-gray-700">
            <span className="rounded-full bg-indigo-100 px-2 py-0.5 text-xs font-medium text-indigo-700 dark:bg-indigo-900/30 dark:text-indigo-300">
              분석
            </span>
            <button
              type="button"
              onClick={onExit}
              aria-label="분석 끝내기"
              title="분석 끝내기"
              className="inline-flex items-center justify-center rounded-lg p-1.5 text-amber-700 transition hover:bg-amber-100 dark:text-amber-400 dark:hover:bg-gray-700"
            >
              <CrossIcon />
            </button>
          </div>

          <div className="flex items-center justify-between gap-3 border-b border-amber-100 px-4 py-2 text-xs dark:border-gray-700">
            <span className={done < total ? 'text-indigo-600 dark:text-indigo-300' : 'text-amber-600 dark:text-amber-400'}>{status}</span>
            <span className="flex items-baseline gap-2">
              {bestSan && (
                <span className="text-gray-500 dark:text-gray-400">
                  최선수 <span className="font-semibold text-gray-800 dark:text-gray-100">{bestSan}</span>
                </span>
              )}
              <span aria-label="평가" className="font-mono text-sm font-bold text-gray-900 dark:text-gray-100">
                {engine.current ? formatScore(engine.current) : '…'}
              </span>
            </span>
          </div>

          <PuzzleAnalysisMoveList
            rows={rows}
            cursor={line.cursor}
            opponentClassification={puzzle.opponentClassification}
            resultOf={engine.resultOf}
            onSelect={(cursor) => setLine((l) => selectCursor(l, cursor))}
          />

          <p className="border-t border-amber-100 px-4 py-2 text-[11px] text-gray-500 dark:border-gray-700 dark:text-gray-400">
            보드에서 양쪽 수를 모두 둘 수 있습니다. ←/→ 로 수를 넘깁니다.
          </p>
          <div className="grid grid-cols-2 gap-2 border-t border-amber-100 p-3 dark:border-gray-700">
            <Link to={puzzleGamePath(puzzle)} className={PUZZLE_SECONDARY_BUTTON}>
              <BoardIcon />
              경기 보러 가기
            </Link>
            <button type="button" onClick={onNext} className={PUZZLE_PRIMARY_BUTTON}>
              다음 퍼즐
              <NextIcon />
            </button>
          </div>
        </aside>
      </div>
    </div>
  )
}
