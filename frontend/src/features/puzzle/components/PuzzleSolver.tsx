import { useEffect, useMemo, useReducer, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { formatEvalScore, formatNumberedMove, TIME_CATEGORY_LABELS, TimeModeIcon, timeModeOf } from '@/features/game'
import { Icon } from '@/shared/components/Icon'
import { NAV_ITEM_ACTIVE, NAV_ITEM_IDLE } from '@/shared/styles/navStyles'
import { BTN_SECONDARY } from '@/shared/styles/buttonStyles'
import { PuzzleBoard, type SquareMarker } from './PuzzleBoard'
import { PuzzleMoveList } from './PuzzleMoveList'
import { PuzzleAnalysis } from './PuzzleAnalysis'
import { ThemeTag } from './ThemeTag'
import { AnalysisIcon, BoardIcon, CheckIcon, CrossIcon, EyeIcon, HintIcon, NextIcon, RetryIcon, SkipIcon } from './PuzzleIcons'
import {
  createSession,
  hintSquare,
  isFinished,
  outcomeOf,
  puzzleReducer,
  type PuzzlePhase,
  type PuzzleSession,
  type SquarePair,
} from '../utils/puzzleSession'
import { appendAttempt, buildTimeline, mistakeAnswerLine, stepPly } from '../utils/puzzleTimeline'
import { playedPosition, solutionPosition, type ComparePosition, type CompareSide } from '../utils/puzzleCompare'
import { puzzleGamePath } from '../utils/gameLink'
import { PUZZLE_THEMES, themeLabel } from '../utils/puzzleThemes'
import { PUZZLE_PRIMARY_BUTTON, PUZZLE_SECONDARY_BUTTON } from '../constants'
import type { MistakeClassification, MistakePuzzle, Puzzle, PuzzleOutcome, TacticPuzzle } from '../types/puzzle'

/** 정답 뒤 상대가 응수하기까지 / 틀린 수를 되돌리기까지 / 좋은 수를 되돌리기까지 / 정답 보기 한 수 간격 (ms) */
const OPPONENT_DELAY = 450
const WRONG_REVERT_DELAY = 700
const GOOD_REVERT_DELAY = 900
const REVEAL_STEP_DELAY = 650

interface PuzzleSolverProps {
  puzzle: Puzzle
  onNext: () => void
  /** 결과가 정해지는 순간(첫 오답·정답 보기·한 번에 풂) 한 번 — 다시 풀기는 기록하지 않는다 */
  onResult?: (outcome: PuzzleOutcome, hintUsed: boolean) => void
}

/**
 * 퍼즐 한 개 풀기 — 왼쪽 보드(내 색이 아래) + 오른쪽 패널 (시안 C: docs/mockups/redesign-pages-ui.html).
 * 풀 때 패널에는 기보와 버튼만 둔다 — 상대·시간·날짜·정답 길이·내 색 안내 문구를 두지 않아 답을 미리 드러내지 않는다.
 * 틀리면 맨 위에 「실패」만, 끝나면 정답/실패 + 「내 실전과 비교」(실전에서 둔 수 ↔ 정답을 눌러 보드를 바꿔 본다).
 * 퍼즐이 바뀌면 key 로 새로 마운트한다. 끝난 뒤 분석 보드(PuzzleAnalysis)로 바꿔 볼 수 있다.
 *
 * 내 실수 퍼즐(mode MISTAKE, 시안 docs/mockups/puzzle-mistakes-ui.html A안)은 한 수로 끝난다.
 * 최선수·메이트면 정답, 좋은 수(goodMoves)면 「더 좋은 수가 있습니다」 뒤 되돌림, 그 밖(실전 수 포함)은 실패.
 * 실전과 같은 수엔 칸 위에 ? / ??, 끝나면 정답 한 줄(수 + 평가)·경기 보러 가기·최선수부터 엔진 수순.
 */
export function PuzzleSolver({ puzzle, onNext, onResult }: PuzzleSolverProps) {
  const [session, dispatch] = useReducer(
    puzzleReducer,
    puzzle,
    (p: Puzzle) => createSession(p.fen, p.solution, p.lastMove, p.goodMoves),
  )
  // 풀고 난 뒤 기보에서 고른 칸 (null = 현재 포지션)
  const [viewPly, setViewPly] = useState<number | null>(null)
  // 풀고 난 뒤 「내 실전과 비교」에서 고른 쪽 (null = 기보가 고른 장면)
  const [compare, setCompare] = useState<CompareSide | null>(null)
  const [analyzing, setAnalyzing] = useState(false)

  // 단계별 자동 진행: 상대 응수 / 틀린 수·좋은 수 되돌리기 / 정답 재생
  useEffect(() => {
    const delays: Partial<Record<PuzzlePhase, [number, () => void]>> = {
      opponent: [OPPONENT_DELAY, () => dispatch({ type: 'opponentReply' })],
      wrong: [WRONG_REVERT_DELAY, () => dispatch({ type: 'revertWrong' })],
      good: [GOOD_REVERT_DELAY, () => dispatch({ type: 'revertGood' })],
      revealing: [REVEAL_STEP_DELAY, () => dispatch({ type: 'revealStep' })],
    }
    const scheduled = delays[session.phase]
    if (!scheduled) return
    const timer = setTimeout(scheduled[1], scheduled[0])
    return () => clearTimeout(timer)
  }, [session.phase, session.step])

  // 결과는 처음 정해질 때 한 번만 알린다
  const outcome = outcomeOf(session)
  const reportedRef = useRef(false)
  useEffect(() => {
    if (!outcome || reportedRef.current) return
    reportedRef.current = true
    onResult?.(outcome, session.hintUsed)
  }, [outcome, session.hintUsed, onResult])

  const finished = isFinished(session.phase)
  const solved = outcome === 'SOLVED'
  const timeline = useMemo(
    () => buildTimeline({ history: puzzle.history, fen: puzzle.fen, lastMove: puzzle.lastMove, played: session.played }),
    [puzzle.history, puzzle.fen, puzzle.lastMove, session.played],
  )
  const comparePositions = useMemo(
    () => ({ game: playedPosition(puzzle.fen, puzzle.playedSan), solution: solutionPosition(puzzle.fen, puzzle.solution) }),
    [puzzle.fen, puzzle.playedSan, puzzle.solution],
  )
  // 「실전에서 둔 수」를 고르면 기보도 실전 수순(게임 수 + 실전에서 둔 수)으로 바꾼다
  const gameTimeline = useMemo(
    () =>
      comparePositions.game
        ? buildTimeline({ history: puzzle.history, fen: puzzle.fen, lastMove: puzzle.lastMove, played: [comparePositions.game.uci] })
        : timeline,
    [comparePositions.game, puzzle.history, puzzle.fen, puzzle.lastMove, timeline],
  )
  // 내 실수: 실전에서 둔 그 수 — 다시 두면 칸 위에 ? / ??
  const gameMark = useMemo(
    () => (puzzle.mode === 'MISTAKE' && comparePositions.game ? { ...comparePositions.game, type: puzzle.playedClassification } : null),
    [puzzle.mode, puzzle.playedClassification, comparePositions.game],
  )
  // 내 실수: 끝나면 최선수부터 엔진 수순, 풀이 중엔 되돌리기 전의 좋은 수·틀린 수를 잠깐 붙인다
  const mistakeTimeline = useMemo(() => {
    if (puzzle.mode !== 'MISTAKE') return null
    const played = finished ? mistakeAnswerLine(puzzle.bestLine, session.played) : session.played
    const base = buildTimeline({ history: puzzle.history, fen: puzzle.fen, lastMove: puzzle.lastMove, played })
    const { attempt } = session
    if (!attempt) return base
    const kind = session.phase === 'good' ? 'puzzle' : gameMark && sameSquares(attempt, gameMark) ? 'played' : 'tried'
    return appendAttempt(base, puzzle.history.length + session.played.length, { ...attempt, fen: session.fen }, kind)
  }, [puzzle, finished, session, gameMark])
  const liveTimeline = mistakeTimeline ?? timeline
  const compared = finished && compare ? comparePositions[compare] : null
  const shownTimeline = compare === 'game' ? gameTimeline : liveTimeline
  const livePly =
    puzzle.mode === 'MISTAKE'
      ? puzzle.history.length - 1 + session.played.length + (session.attempt ? 1 : 0)
      : timeline.length > 0
        ? timeline[timeline.length - 1].ply
        : null
  // 기보에서 따로 고르지 않았을 때 강조할 칸: 비교 중이면 퍼즐 첫 수, 아니면 마지막 수
  const anchorPly = compared ? puzzle.history.length : livePly
  const viewed = finished && viewPly != null ? shownTimeline.find((p) => p.ply === viewPly && p.fen != null) : undefined

  function selectPly(ply: number) {
    setViewPly(ply === anchorPly ? null : ply)
  }

  function toggleCompare(side: CompareSide) {
    setViewPly(null)
    setCompare((current) => (current === side ? null : side))
  }

  function restart() {
    setViewPly(null)
    setCompare(null)
    dispatch({ type: 'reset' })
  }

  // 풀고 난 뒤 ←/→ 로 기보 이동 (분석 보드는 자기 키 처리를 쓴다)
  useEffect(() => {
    if (!finished || analyzing || livePly == null) return
    function onKeyDown(e: KeyboardEvent) {
      if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return
      const target = e.target as HTMLElement | null
      if (target?.closest('input, textarea, [contenteditable="true"], [role="dialog"]')) return
      e.preventDefault()
      const current = viewPly ?? (anchorPly as number)
      const next = stepPly(shownTimeline, current, e.key === 'ArrowLeft' ? -1 : 1)
      if (next != null) setViewPly(next === anchorPly ? null : next)
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [finished, analyzing, livePly, anchorPly, viewPly, shownTimeline])

  if (finished && analyzing) {
    return <PuzzleAnalysis puzzle={puzzle} onExit={() => setAnalyzing(false)} onNext={onNext} />
  }

  // 보드: 기보에서 고른 장면 > 비교 장면 > 지금 장면
  const board = viewed
    ? { fen: viewed.fen ?? session.fen, lastMove: viewed.from && viewed.to ? { from: viewed.from, to: viewed.to } : null, marker: null }
    : compared
      ? {
          fen: compared.fen,
          lastMove: { from: compared.from, to: compared.to },
          // 정답 보기로 본 수에는 ✓를 붙이지 않는다 — 직접 찾았을 때만
          marker: compare === 'solution' && solved ? ({ square: compared.to, type: 'good' } as const) : null,
        }
      : {
          fen: session.fen,
          // 좋은 수는 틀린 수가 아니라 보통 수처럼 강조한다
          lastMove: session.phase === 'good' && session.attempt ? { from: session.attempt.from, to: session.attempt.to } : session.lastMove,
          marker: markerOf(session, gameMark),
        }
  const showingLive = !compared && !viewed

  return (
    <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_340px]">
      <div className="mx-auto w-full max-w-[640px]">
        <PuzzleBoard
          fen={board.fen}
          orientation={puzzle.color === 'WHITE' ? 'white' : 'black'}
          interactive={session.phase === 'playing'}
          lastMove={board.lastMove}
          wrongMove={showingLive ? session.wrongMove : null}
          hintSquare={showingLive ? hintSquare(session) : null}
          marker={board.marker}
          onMove={(from, to, promotion) => dispatch({ type: 'move', from, to, promotion })}
        />
      </div>

      {/* 넓은 화면: 패널을 보드 높이에 맞춘다 (absolute 라 패널 내용이 행 높이를 늘리지 않음) */}
      <div className="relative">
        <aside
          aria-label="퍼즐 패널"
          className="flex flex-col overflow-hidden rounded-lg bg-white ring-1 ring-stone-200 xl:absolute xl:inset-0 dark:bg-surface-dark dark:ring-stone-800"
        >
          {finished ? (
            <section aria-label="퍼즐 결과" className="flex min-h-0 flex-1 flex-col">
              {puzzle.mode === 'MISTAKE' ? (
                <>
                  <OutcomeHead solved={solved} />
                  <MistakeAnswer puzzle={puzzle} bestSan={comparePositions.solution?.san ?? null} />
                  {/* 정답 한 줄은 그대로 두고 기보만 스크롤 — 게임이 길어도 퍼즐 장면(최선수)이 보이게 */}
                  <div className="flex min-h-0 flex-1 flex-col border-t border-stone-200 px-1 py-3 dark:border-stone-800">
                    <PuzzleMoveList
                      className="max-h-64 xl:max-h-none"
                      timeline={shownTimeline}
                      opponentClassification={null}
                      playedClassification={puzzle.playedClassification}
                      currentPly={viewed ? viewed.ply : anchorPly}
                      onSelect={selectPly}
                      startAtEnd
                    />
                  </div>
                </>
              ) : (
                <>
                  <ResultHead puzzle={puzzle} solved={solved} hintUsed={session.hintUsed} />
                  <div className="min-h-0 flex-1 overflow-y-auto [scrollbar-width:thin]">
                    <CompareSection
                      puzzle={puzzle}
                      solved={solved}
                      compare={compare}
                      positions={comparePositions}
                      onCompare={toggleCompare}
                    />
                    <div className="border-t border-stone-200 px-1 py-3 dark:border-stone-800">
                      <p className="mb-1.5 px-3 text-[13px] font-bold text-stone-800 dark:text-stone-100">
                        {compare === 'game' ? '실전 기보' : '정답 수순'}
                      </p>
                      <PuzzleMoveList
                        className="max-h-64 xl:max-h-none"
                        timeline={shownTimeline}
                        opponentClassification={puzzle.opponentClassification}
                        currentPly={viewed ? viewed.ply : anchorPly}
                        onSelect={selectPly}
                      />
                    </div>
                  </div>
                </>
              )}
            </section>
          ) : (
            <>
              {session.betterMoveExists ? <BetterMoveHead /> : session.failed && <OutcomeHead solved={false} />}
              <div className="flex min-h-0 flex-1 flex-col px-1 py-2">
                <PuzzleMoveList
                  className="max-h-64 xl:max-h-none"
                  timeline={liveTimeline}
                  opponentClassification={puzzle.opponentClassification}
                  playedClassification={puzzle.playedClassification}
                  currentPly={livePly}
                />
              </div>
            </>
          )}

          {/* 한 줄의 버튼은 같은 크기 (3칸) */}
          <div className="grid grid-cols-3 gap-2 border-t border-stone-200 p-3 dark:border-stone-800">
            {finished ? (
              <>
                <button type="button" onClick={restart} className={PUZZLE_SECONDARY_BUTTON}>
                  <RetryIcon />
                  다시 풀기
                </button>
                <button type="button" onClick={() => setAnalyzing(true)} className={PUZZLE_SECONDARY_BUTTON}>
                  <AnalysisIcon />
                  분석
                </button>
                <button type="button" onClick={onNext} className={PUZZLE_PRIMARY_BUTTON}>
                  다음 퍼즐
                  <NextIcon />
                </button>
              </>
            ) : (
              <>
                <button
                  type="button"
                  onClick={() => dispatch({ type: 'hint' })}
                  disabled={session.phase !== 'playing' || session.hintUsed}
                  className={PUZZLE_SECONDARY_BUTTON}
                >
                  <HintIcon />
                  힌트
                </button>
                <button
                  type="button"
                  onClick={() => dispatch({ type: 'reveal' })}
                  disabled={session.phase === 'revealing'}
                  className={PUZZLE_SECONDARY_BUTTON}
                >
                  <EyeIcon />
                  정답 보기
                </button>
                <button type="button" onClick={onNext} className={PUZZLE_SECONDARY_BUTTON}>
                  건너뛰기
                  <SkipIcon />
                </button>
              </>
            )}
          </div>
        </aside>
      </div>
    </div>
  )
}

function sameSquares(a: SquarePair, b: SquarePair): boolean {
  return a.from === b.from && a.to === b.to
}

/**
 * 칸 위 표시: 틀린 수 ✗ / 방금 둔 정답 수 ✓ (정답 보기로 재생한 수엔 없음).
 * 내 실수 퍼즐: 실전과 같은 수면 ✗ 대신 그 수의 기보 기호(? / ??), 좋은 수면 흰 바탕 ✓
 */
function markerOf(session: PuzzleSession, gameMark: (SquarePair & { type: MistakeClassification }) | null): SquareMarker | null {
  if (session.phase === 'wrong' && session.wrongMove) {
    const type = gameMark && sameSquares(session.wrongMove, gameMark) ? gameMark.type : 'bad'
    return { square: session.wrongMove.to, type }
  }
  if (session.phase === 'good' && session.attempt) return { square: session.attempt.to, type: 'decent' }
  if ((session.phase === 'opponent' || session.phase === 'solved') && session.lastMove) {
    return { square: session.lastMove.to, type: 'good' }
  }
  return null
}

const OUTCOME_HEAD = {
  solved: 'border-b border-win/20 bg-win/[0.07] dark:border-win-dark/20 dark:bg-win-dark/10',
  failed: 'border-b border-loss/20 bg-loss/[0.07] dark:border-loss-dark/20 dark:bg-loss-dark/10',
}

/** 정답/실패 표시 — 원 안의 ✓/✗ + 글자. 실패 줄과 결과 머리가 같은 모양이라 바뀌어도 글자 위치가 그대로다 */
function OutcomeLabel({ solved, children }: { solved: boolean; children?: React.ReactNode }) {
  return (
    <div
      role="status"
      className={`flex items-center gap-2 text-[16px] font-extrabold ${solved ? 'text-win dark:text-win-dark' : 'text-loss dark:text-loss-dark'}`}
    >
      <span
        aria-hidden
        className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-white ${solved ? 'bg-win dark:bg-win-dark' : 'bg-loss dark:bg-loss-dark'}`}
      >
        {solved ? <CheckIcon className="h-3.5 w-3.5" strokeWidth={3} /> : <CrossIcon className="h-3.5 w-3.5" strokeWidth={3} />}
      </span>
      {solved ? '정답' : '실패'}
      {children}
    </div>
  )
}

/**
 * 정답/실패 한 줄 — 한 번 틀린 뒤(결과는 실패로 확정, 계속 둘 수는 있다)와
 * 내 실수 퍼즐의 결과 머리(정답/실패만)에 쓴다
 */
function OutcomeHead({ solved }: { solved: boolean }) {
  return (
    <div className={`px-4 py-3.5 ${solved ? OUTCOME_HEAD.solved : OUTCOME_HEAD.failed}`}>
      <OutcomeLabel solved={solved} />
    </div>
  )
}

/** 내 실수 퍼즐에서 좋은 수(goodMoves)를 둔 뒤 — 실패가 아니고, 되돌린 뒤 다음 수를 둘 때까지 남는다 */
function BetterMoveHead() {
  return (
    <div className={`px-4 py-3.5 ${OUTCOME_HEAD.solved}`}>
      <div role="status" className="flex items-center gap-2 text-[16px] font-extrabold text-win dark:text-win-dark">
        <span
          aria-hidden
          className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full border-2 border-win bg-white text-win dark:border-win-dark dark:bg-transparent dark:text-win-dark"
        >
          <CheckIcon className="h-3.5 w-3.5" strokeWidth={3} />
        </span>
        더 좋은 수가 있습니다
      </div>
    </div>
  )
}

/** 내 실수 퍼즐 결과 — 정답 한 줄(최선수 + 평가, 백 기준)과 경기 보러 가기 */
function MistakeAnswer({ puzzle, bestSan }: { puzzle: MistakePuzzle; bestSan: string | null }) {
  const evaluation = puzzle.answerEval
  const hasEval = evaluation != null && (evaluation.cp != null || evaluation.mate != null)
  return (
    <section aria-label="정답" className="px-3 py-3">
      {bestSan && (
        <div className="flex w-full items-center gap-3 px-3 py-2.5 text-[14px]">
          <span className="w-12 text-[13px] text-stone-500 dark:text-stone-400">정답</span>
          <b className="tabular-nums text-stone-900 dark:text-stone-50">{formatNumberedMove(puzzle.moveIndex, bestSan)}</b>
          {hasEval && (
            <span className="ml-auto text-[14px] font-semibold tabular-nums text-stone-700 dark:text-stone-200">
              {formatEvalScore({ cp: evaluation.cp ?? null, mate: evaluation.mate ?? null })}
            </span>
          )}
        </div>
      )}
      <Link to={puzzleGamePath(puzzle)} className={`${BTN_SECONDARY} mt-2 w-full`}>
        <BoardIcon />
        경기 보러 가기
      </Link>
    </section>
  )
}

/** 결과 머리 — 정답/실패(+ 힌트 사용), 오른쪽에 전술 테마(마우스를 올리면 설명) */
function ResultHead({ puzzle, solved, hintUsed }: { puzzle: TacticPuzzle; solved: boolean; hintUsed: boolean }) {
  const playerMoveCount = Math.ceil(puzzle.solution.length / 2)
  return (
    <div className={`px-4 py-3.5 ${solved ? OUTCOME_HEAD.solved : OUTCOME_HEAD.failed}`}>
      <div className="flex items-start gap-2">
        <OutcomeLabel solved={solved}>
          {hintUsed && (
            <span className="rounded-full bg-stone-200/70 px-2 py-0.5 text-[11px] font-bold text-stone-600 dark:bg-white/10 dark:text-stone-300">
              힌트 사용
            </span>
          )}
        </OutcomeLabel>
        {/* 여러 개면 오른쪽에 붙은 채로 줄을 바꾼다 */}
        <div className="ml-auto flex min-h-6 flex-wrap items-center justify-end gap-1">
          {puzzle.themes.length === 0 ? (
            <span className="text-[12px] text-stone-500 dark:text-stone-400">전술 테마 없음</span>
          ) : (
            puzzle.themes.map((theme) => (
              <ThemeTag key={theme} label={themeLabel(theme, playerMoveCount)} description={PUZZLE_THEMES[theme].description} />
            ))
          )}
        </div>
      </div>
      {solved && (
        <p className="mt-1 text-[13px] text-stone-600 dark:text-stone-300">
          {puzzle.foundInGame ? '실전에서도 찾은 수입니다.' : '실전에서 놓친 수를 찾았습니다.'}
        </p>
      )}
    </div>
  )
}

/**
 * 「내 실전과 비교」 — 실전에서 둔 수와 정답 첫 수를 눌러 보드에서 비교하고(다시 누르면 지금 장면), 그 게임으로 간다.
 * 둘 수 없는 수(예상 밖 데이터)는 버튼을 숨긴다
 */
function CompareSection({ puzzle, solved, compare, positions, onCompare }: {
  puzzle: TacticPuzzle
  solved: boolean
  compare: CompareSide | null
  positions: Record<CompareSide, ComparePosition | null>
  onCompare: (side: CompareSide) => void
}) {
  const mode = timeModeOf(puzzle.game.timeCategory)
  return (
    <section aria-label="내 실전과 비교" className="px-4 py-4">
      <div className="mb-2 flex items-center justify-between gap-2">
        <b className="text-[13px] font-bold text-stone-800 dark:text-stone-100">내 실전과 비교</b>
        <span className="flex items-center gap-1 text-[12px] text-stone-500 dark:text-stone-400">
          {mode && <TimeModeIcon mode={mode} size={15} />}
          {TIME_CATEGORY_LABELS[puzzle.game.timeCategory]} · {formatGameDate(puzzle.game.playedAt)}
        </span>
      </div>
      {positions.game && (
        <CompareButton
          label="실전에서 둔 수"
          move={formatNumberedMove(puzzle.moveIndex, positions.game.san)}
          pressed={compare === 'game'}
          onClick={() => onCompare('game')}
        />
      )}
      {positions.solution && (
        <CompareButton
          label={solved ? '이번에 찾은 수' : '정답'}
          move={formatNumberedMove(puzzle.moveIndex, positions.solution.san)}
          pressed={compare === 'solution'}
          onClick={() => onCompare('solution')}
        />
      )}
      {puzzle.foundInGame && <p className="mt-2 px-3 text-[12px] text-win dark:text-win-dark">실전에서도 같은 수를 뒀습니다.</p>}
      {puzzle.themes.map((theme) => (
        <p key={theme} className="mt-3 text-[13px] leading-5 text-stone-600 dark:text-stone-300">
          <b className="text-stone-800 dark:text-stone-100">{PUZZLE_THEMES[theme].label}</b> — {PUZZLE_THEMES[theme].description}.
        </p>
      ))}
      <Link to={puzzleGamePath(puzzle)} className={`${BTN_SECONDARY} mt-3 w-full`}>
        <BoardIcon />
        경기 보러 가기
      </Link>
    </section>
  )
}

function CompareButton({ label, move, pressed, onClick }: { label: string; move: string; pressed: boolean; onClick: () => void }) {
  return (
    <button
      type="button"
      aria-pressed={pressed}
      onClick={onClick}
      className={`flex w-full items-center gap-2 rounded-md px-3 py-2 text-[13px] transition ${pressed ? NAV_ITEM_ACTIVE : NAV_ITEM_IDLE}`}
    >
      {label}
      <b className="ml-auto tabular-nums">{move}</b>
      <Icon name="chevronRight" className="h-3.5 w-3.5 text-stone-400" />
    </button>
  )
}

/** 2026.12.14 */
function formatGameDate(iso: string): string {
  const date = new Date(iso)
  return `${date.getFullYear()}.${String(date.getMonth() + 1).padStart(2, '0')}.${String(date.getDate()).padStart(2, '0')}`
}
