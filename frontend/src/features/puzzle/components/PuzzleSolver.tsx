import { useEffect, useMemo, useReducer, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { formatNumberedMove } from '@/features/game/utils/moveNumber'
import { TIME_CATEGORY_LABELS } from '@/features/game/utils/timeCategory'
import { PuzzleBoard, type SquareMarker } from './PuzzleBoard'
import { PuzzleMoveList } from './PuzzleMoveList'
import { ThemeTag } from './ThemeTag'
import { CheckIcon, CrossIcon, EyeIcon, HintIcon, NextIcon, RetryIcon, SkipIcon } from './PuzzleIcons'
import {
  createSession,
  hintSquare,
  isFinished,
  outcomeOf,
  playerProgress,
  puzzleReducer,
  solutionToSan,
  type PuzzlePhase,
  type PuzzleSession,
} from '../utils/puzzleSession'
import { buildTimeline, stepPly } from '../utils/puzzleTimeline'
import { formatLine, formatPlayedDate } from '../utils/puzzleFormat'
import { PUZZLE_THEMES, themeLabel } from '../utils/puzzleThemes'
import type { Puzzle, PuzzleOutcome } from '../types/puzzle'

/** 정답 뒤 상대가 응수하기까지 / 틀린 수를 되돌리기까지 / 정답 보기 한 수 간격 (ms) */
const OPPONENT_DELAY = 450
const WRONG_REVERT_DELAY = 700
const REVEAL_STEP_DELAY = 650

const PRIMARY_BUTTON =
  'inline-flex items-center justify-center gap-1.5 rounded-lg bg-amber-800 px-4 py-2 text-sm font-semibold text-amber-50 transition hover:bg-amber-900 dark:bg-amber-700 dark:hover:bg-amber-600'
const SECONDARY_BUTTON =
  'inline-flex items-center justify-center gap-1.5 rounded-lg border border-amber-300 bg-white px-4 py-2 text-sm font-medium text-amber-800 transition hover:bg-amber-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-gray-600 dark:bg-gray-800 dark:text-amber-300 dark:hover:bg-gray-700'
const ICON_BUTTON =
  'inline-flex items-center justify-center rounded-lg px-3 py-2 text-amber-700 transition hover:bg-amber-100 dark:text-amber-400 dark:hover:bg-gray-700'

interface PuzzleSolverProps {
  puzzle: Puzzle
  onNext: () => void
  /** 결과가 정해지는 순간(첫 오답·정답 보기·한 번에 풂) 한 번 — 다시 풀기는 기록하지 않는다 */
  onResult?: (outcome: PuzzleOutcome, hintUsed: boolean) => void
}

/**
 * 퍼즐 한 개 풀기 — 왼쪽 보드(내 색이 아래) + 오른쪽 패널(상대·진행, 기보, 실패/결과, 버튼).
 * 정답·오답은 문구 대신 보드 칸 위 ✓/✗ 로 알린다. 퍼즐이 바뀌면 key 로 새로 마운트한다.
 */
export function PuzzleSolver({ puzzle, onNext, onResult }: PuzzleSolverProps) {
  const [session, dispatch] = useReducer(
    puzzleReducer,
    puzzle,
    (p: Puzzle) => createSession(p.fen, p.solution, p.lastMove),
  )
  // 풀고 난 뒤 기보에서 고른 칸 (null = 현재 포지션)
  const [viewPly, setViewPly] = useState<number | null>(null)

  // 단계별 자동 진행: 상대 응수 / 틀린 수 되돌리기 / 정답 재생
  useEffect(() => {
    const delays: Partial<Record<PuzzlePhase, [number, () => void]>> = {
      opponent: [OPPONENT_DELAY, () => dispatch({ type: 'opponentReply' })],
      wrong: [WRONG_REVERT_DELAY, () => dispatch({ type: 'revertWrong' })],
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
  const timeline = useMemo(
    () => buildTimeline({ history: puzzle.history, fen: puzzle.fen, lastMove: puzzle.lastMove, played: session.played }),
    [puzzle.history, puzzle.fen, puzzle.lastMove, session.played],
  )
  const livePly = timeline.length > 0 ? timeline[timeline.length - 1].ply : null
  const viewed = finished && viewPly != null ? timeline.find((p) => p.ply === viewPly && p.fen != null) : undefined

  function selectPly(ply: number) {
    setViewPly(ply === livePly ? null : ply)
  }

  function restart() {
    setViewPly(null)
    dispatch({ type: 'reset' })
  }

  // 풀고 난 뒤 ←/→ 로 기보 이동
  useEffect(() => {
    if (!finished || livePly == null) return
    function onKeyDown(e: KeyboardEvent) {
      if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return
      const target = e.target as HTMLElement | null
      if (target?.closest('input, textarea, [contenteditable="true"], [role="dialog"]')) return
      e.preventDefault()
      const current = viewPly ?? (livePly as number)
      const next = stepPly(timeline, current, e.key === 'ArrowLeft' ? -1 : 1)
      if (next != null) setViewPly(next === livePly ? null : next)
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [finished, livePly, viewPly, timeline])

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,640px)_340px] lg:justify-center">
      <div className="mx-auto w-full max-w-[640px]">
        <PuzzleBoard
          fen={viewed?.fen ?? session.fen}
          orientation={puzzle.color === 'WHITE' ? 'white' : 'black'}
          interactive={session.phase === 'playing'}
          lastMove={viewed?.from && viewed.to ? { from: viewed.from, to: viewed.to } : session.lastMove}
          wrongMove={viewed ? null : session.wrongMove}
          hintSquare={viewed ? null : hintSquare(session)}
          marker={viewed ? null : markerOf(session)}
          onMove={(from, to, promotion) => dispatch({ type: 'move', from, to, promotion })}
        />
      </div>

      {/* 큰 화면: 패널을 보드 높이에 맞춘다 (absolute 라 패널 내용이 행 높이를 늘리지 않음) */}
      <div className="relative">
        <aside
          aria-label="퍼즐 패널"
          className="flex flex-col rounded-xl border border-amber-200 bg-white shadow-sm lg:absolute lg:inset-0 dark:border-gray-700 dark:bg-gray-800"
        >
          <PanelHeader puzzle={puzzle} session={session} finished={finished} />
          <PuzzleMoveList
            className="max-h-64 lg:max-h-none"
            timeline={timeline}
            opponentClassification={puzzle.opponentClassification}
            currentPly={viewed ? viewed.ply : livePly}
            onSelect={finished ? selectPly : undefined}
          />

          {finished ? <PuzzleResult puzzle={puzzle} session={session} /> : session.failed && <FailedBar />}

          <div className="flex gap-2 border-t border-amber-100 p-3 dark:border-gray-700">
            {finished ? (
              <>
                <button type="button" onClick={restart} className={SECONDARY_BUTTON}>
                  <RetryIcon />
                  다시 풀기
                </button>
                <button type="button" onClick={onNext} className={`${PRIMARY_BUTTON} flex-1`}>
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
                  className={`${SECONDARY_BUTTON} flex-1`}
                >
                  <HintIcon />
                  힌트
                </button>
                <button
                  type="button"
                  onClick={() => dispatch({ type: 'reveal' })}
                  disabled={session.phase === 'revealing'}
                  className={`${SECONDARY_BUTTON} flex-1`}
                >
                  <EyeIcon />
                  정답 보기
                </button>
                <button type="button" onClick={onNext} aria-label="건너뛰기" title="건너뛰기" className={ICON_BUTTON}>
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

/** 칸 위 표시: 틀린 수 ✗ / 방금 둔 정답 수 ✓ (정답 보기로 재생한 수엔 없음) */
function markerOf(session: PuzzleSession): SquareMarker | null {
  if (session.phase === 'wrong' && session.wrongMove) return { square: session.wrongMove.to, type: 'bad' }
  if ((session.phase === 'opponent' || session.phase === 'solved') && session.lastMove) {
    return { square: session.lastMove.to, type: 'good' }
  }
  return null
}

const HINT_BADGE = (
  <span className="rounded-full bg-emerald-100 px-2 py-0.5 text-xs font-semibold text-emerald-700 dark:bg-emerald-900/40 dark:text-emerald-300">
    힌트 사용
  </span>
)

/** 패널 머리: 어느 게임(상대·시간 분류·날짜) + 힌트 사용 + 내 수 진행 점 */
function PanelHeader({ puzzle, session, finished }: { puzzle: Puzzle; session: PuzzleSession; finished: boolean }) {
  const { opponent, timeCategory, playedAt, nickname } = puzzle.game
  const { done, total } = playerProgress(session)
  const meta = [nickname, TIME_CATEGORY_LABELS[timeCategory] ?? timeCategory, formatPlayedDate(playedAt)]
    .filter(Boolean)
    .join(' · ')

  return (
    <div className="flex items-center justify-between gap-3 border-b border-amber-100 px-4 py-3 dark:border-gray-700">
      <div className="min-w-0 text-xs leading-relaxed text-gray-500 dark:text-gray-400">
        <p className="truncate">
          <span className="font-semibold text-gray-800 dark:text-gray-100">vs {opponent.name}</span>
          {opponent.rating != null && ` (${opponent.rating})`}
        </p>
        <p className="truncate">{meta}</p>
      </div>
      <div className="flex shrink-0 items-center gap-2">
        {session.hintUsed && !finished && HINT_BADGE}
        {total > 1 && (
          <span role="img" aria-label={`내 수 ${done}/${total}`} className="flex gap-1">
            {Array.from({ length: total }, (_, i) => (
              <span
                key={i}
                className={`h-2 w-2 rounded-full ${i < done ? 'bg-amber-600 dark:bg-amber-400' : 'bg-amber-200 dark:bg-gray-600'}`}
              />
            ))}
          </span>
        )}
      </div>
    </div>
  )
}

/**
 * 정답/실패 원형 아이콘 — 실패 줄과 결과 카드가 같은 크기·간격(gap-2.5)을 써서
 * 결과 카드로 바뀌어도 "실패" 글자 위치가 그대로다
 */
function OutcomeIcon({ solved }: { solved: boolean }) {
  return (
    <span
      className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-white ${solved ? 'bg-emerald-500' : 'bg-red-500'}`}
    >
      {solved ? <CheckIcon className="h-3.5 w-3.5" strokeWidth={3} /> : <CrossIcon className="h-3.5 w-3.5" strokeWidth={3} />}
    </span>
  )
}

/** 한 번 틀린 뒤 — 결과는 실패로 확정, 계속 둘 수는 있다 */
function FailedBar() {
  return (
    <div
      role="status"
      className="flex items-center gap-2.5 border-t border-red-200 bg-red-50 px-4 py-3 text-base font-bold text-red-700 dark:border-red-900/60 dark:bg-red-950/40 dark:text-red-400"
    >
      <OutcomeIcon solved={false} />
      실패
    </div>
  )
}

/**
 * 풀고 나서 공개: 정답/실패, 실전에서 찾았는지, 정답 수순, 전술 테마(마우스를 올리면 설명), 원본 게임.
 * 아이콘은 왼쪽 칸에 두고, 제목부터 링크까지 모든 글자를 아이콘 오른쪽 한 줄에 맞춘다.
 */
function PuzzleResult({ puzzle, session }: { puzzle: Puzzle; session: PuzzleSession }) {
  const solved = outcomeOf(session) === 'SOLVED'
  const line = useMemo(
    () => formatLine(puzzle.moveIndex, solutionToSan(puzzle.fen, puzzle.solution)),
    [puzzle.moveIndex, puzzle.fen, puzzle.solution],
  )
  const playerMoveCount = Math.ceil(puzzle.solution.length / 2)

  return (
    <section
      aria-label="퍼즐 결과"
      className={`flex gap-2.5 border-t px-4 py-4 ${
        solved
          ? 'border-emerald-200 bg-emerald-50/60 dark:border-emerald-900/60 dark:bg-emerald-950/30'
          : 'border-red-200 bg-red-50/60 dark:border-red-900/60 dark:bg-red-950/30'
      }`}
    >
      <OutcomeIcon solved={solved} />
      <div className="min-w-0 flex-1 space-y-2.5">
        {/* 아이콘(h-6)과 같은 높이로 맞춰 세로 가운데도 맞는다 */}
        <div role="status" className="flex h-6 items-center gap-2">
          <span className={`text-base font-bold ${solved ? 'text-emerald-700 dark:text-emerald-400' : 'text-red-700 dark:text-red-400'}`}>
            {solved ? '정답' : '실패'}
          </span>
          {session.hintUsed && <span className="ml-auto">{HINT_BADGE}</span>}
        </div>

        {/* 배지 대신 색 글자 — 배지 안쪽 여백 때문에 글자 시작점이 어긋나지 않게 */}
        <p className="text-xs text-gray-600 dark:text-gray-300">
          <span
            className={`font-semibold ${
              puzzle.foundInGame ? 'text-green-700 dark:text-green-400' : 'text-orange-700 dark:text-orange-400'
            }`}
          >
            {puzzle.foundInGame ? '실전에서 찾은 수' : '실전에서 놓친 수'}
          </span>
          <span className="mx-1.5 text-gray-400 dark:text-gray-500" aria-hidden="true">·</span>
          실전: {formatNumberedMove(puzzle.moveIndex, puzzle.playedSan)}
        </p>

        <p className="break-words font-mono text-sm text-gray-900 dark:text-gray-100">{line}</p>

        {puzzle.themes.length === 0 ? (
          <p className="text-xs text-gray-500 dark:text-gray-400">판정된 전술 테마가 없어요.</p>
        ) : (
          <div className="flex flex-wrap gap-1.5">
            {puzzle.themes.map((theme) => (
              <ThemeTag
                key={theme}
                label={themeLabel(theme, playerMoveCount)}
                description={PUZZLE_THEMES[theme]?.description ?? ''}
              />
            ))}
          </div>
        )}

        <Link
          to={`/games/${puzzle.game.id}?move=${puzzle.moveIndex - 1}`}
          className="inline-flex text-sm font-medium text-amber-700 hover:underline dark:text-amber-400"
        >
          원본 게임에서 보기 &rarr;
        </Link>
      </div>
    </section>
  )
}
