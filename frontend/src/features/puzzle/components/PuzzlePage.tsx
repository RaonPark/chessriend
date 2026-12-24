import { useState } from 'react'
import { Link } from 'react-router-dom'
import { MiniBoard } from '@/features/game'
import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { Icon } from '@/shared/components/Icon'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { BTN_PRIMARY, BTN_SECONDARY } from '@/shared/styles/buttonStyles'
import { useMistakeCounts, usePuzzleThemes, useRandomPuzzle } from '../api/queries'
import { useRecordPuzzleAttempt } from '../api/mutations'
import type { RandomPuzzleCondition } from '../api/queryKeys'
import { PUZZLE_THEMES } from '../utils/puzzleThemes'
import { mistakeFilterParams } from '../utils/mistakeFilters'
import { PuzzleSolver } from './PuzzleSolver'
import { PuzzleThemeLnb } from './PuzzleThemeLnb'
import { PuzzleMistakeLnb } from './PuzzleMistakeLnb'
import { PuzzleModeSegment } from './PuzzleModeSegment'
import { RetryIcon } from './PuzzleIcons'
import type { MistakeFilter, PuzzleMode, PuzzleTheme } from '../types/puzzle'

const PANEL = 'rounded-lg bg-white ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800'

/**
 * 퍼즐 페이지 (시안 C + 내 실수 시안 A안) — 왼쪽 메뉴 맨 위 「전술 | 내 실수」, 그 아래 종류별 메뉴, 오른쪽 퍼즐.
 * - 전술: 내 게임에서 상대가 실수한 순간. 테마로 골라 풀고, 각 퍼즐의 테마는 풀고 나서 공개한다
 * - 내 실수: 실전에서 내가 실수·블런더를 둔 장면. 종류별·장면별로 골라 푼다. 보드 위 제목·진행 바 없이
 *   보드가 왼쪽 메뉴와 같은 높이에서 시작한다(남은 수는 왼쪽 메뉴 숫자로)
 * 이 브라우저에서 이미 푼(결과가 정해진) 퍼즐은 다시 내지 않고, 「푼 퍼즐 포함」을 켜면 함께 낸다.
 */
export function PuzzlePage() {
  const [mode, setMode] = useState<PuzzleMode>('TACTIC')
  const [theme, setTheme] = useState<PuzzleTheme | null>(null)
  const [mistakeFilter, setMistakeFilter] = useState<MistakeFilter>(null)
  const [includeSolved, setIncludeSolved] = useState(false)
  // "다음 퍼즐"마다 올려 새 퍼즐을 받는다
  const [seq, setSeq] = useState(0)
  const [exclude, setExclude] = useState<string | null>(null)
  // 좁은 화면에서 왼쪽 메뉴 펼침
  const [menuOpen, setMenuOpen] = useState(false)

  const isMistake = mode === 'MISTAKE'
  const condition: RandomPuzzleCondition = isMistake
    ? { mode, ...mistakeFilterParams(mistakeFilter), includeSolved }
    : { theme, includeSolved }
  const { data, isLoading, error, refetch } = useRandomPuzzle({ condition, seq, exclude })
  const { data: counts } = usePuzzleThemes()
  const { data: mistakeCounts } = useMistakeCounts(isMistake)
  const recordAttempt = useRecordPuzzleAttempt()

  function showNext(currentId: string | null) {
    setExclude(currentId)
    setSeq((s) => s + 1)
  }

  function changeIncludeSolved(next: boolean) {
    setIncludeSolved(next)
    setSeq((s) => s + 1)
  }

  function selectTheme(next: PuzzleTheme | null) {
    setTheme(next)
    setExclude(null)
    // 같은 테마로 돌아와도 캐시된 옛 퍼즐 대신 새로 받는다
    setSeq((s) => s + 1)
    setMenuOpen(false)
  }

  function selectMistakeFilter(next: MistakeFilter) {
    setMistakeFilter(next)
    setExclude(null)
    setSeq((s) => s + 1)
    setMenuOpen(false)
  }

  // 종류를 바꾸면 그 종류의 「모든 퍼즐 / 모든 실수」부터
  function changeMode(next: PuzzleMode) {
    if (next === mode) return
    setMode(next)
    setTheme(null)
    setMistakeFilter(null)
    setExclude(null)
    setSeq((s) => s + 1)
  }

  const hasNoPuzzles = data != null && data.totalCount === 0
  const allSolved = data != null && data.puzzle == null && data.totalCount > 0
  const progress = theme ? counts?.themes.find((t) => t.theme === theme) : counts
  const total = progress ? ('count' in progress ? progress.count : progress.totalCount) : 0
  const remaining = progress ? ('remaining' in progress ? progress.remaining : progress.remainingCount) : 0

  return (
    <div className="grid gap-7 md:grid-cols-[236px_minmax(0,1fr)]">
      <aside id="puzzle-themes" className={`${menuOpen ? 'block' : 'hidden'} self-start md:sticky md:top-6 md:block`}>
        {/* 좁은 화면에서는 본문 위의 세그먼트를 쓴다 */}
        <div className="mb-5 hidden md:block">
          <PuzzleModeSegment value={mode} onChange={changeMode} />
        </div>
        {isMistake ? (
          <PuzzleMistakeLnb
            counts={mistakeCounts}
            selected={mistakeFilter}
            onSelect={selectMistakeFilter}
            includeSolved={includeSolved}
            onIncludeSolvedChange={changeIncludeSolved}
          />
        ) : (
          <PuzzleThemeLnb
            counts={counts}
            selected={theme}
            onSelect={selectTheme}
            includeSolved={includeSolved}
            onIncludeSolvedChange={changeIncludeSolved}
          />
        )}
      </aside>

      <div className="min-w-0">
        <div className="mb-4 max-w-[260px] md:hidden">
          <PuzzleModeSegment value={mode} onChange={changeMode} />
        </div>
        {/* 내 실수: 제목·진행 바가 없어 넓은 화면에서는 이 줄을 통째로 뺀다(좁은 화면의 「분류」 버튼만) */}
        <div className={`mb-4 flex flex-wrap items-center gap-x-4 gap-y-2 ${isMistake ? 'md:hidden' : ''}`}>
          <button
            type="button"
            aria-expanded={menuOpen}
            aria-controls="puzzle-themes"
            onClick={() => setMenuOpen((v) => !v)}
            className={`${BTN_SECONDARY} px-2.5 py-1.5 md:hidden`}
          >
            <Icon name="list" />
            {isMistake ? '분류' : '테마'}
          </button>
          {!isMistake && (
            <>
              <h1 className="text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">
                {theme ? PUZZLE_THEMES[theme].label : '모든 퍼즐'}
              </h1>
              {total > 0 && <Progress solved={total - remaining} total={total} />}
            </>
          )}
        </div>

        {isLoading ? (
          <LoadingSpinner />
        ) : error ? (
          <ErrorMessage message="퍼즐을 불러오지 못했습니다." onRetry={() => refetch()} />
        ) : hasNoPuzzles || !data ? (
          isMistake ? (
            <EmptyState
              title="아직 내 실수 퍼즐이 없습니다."
              lines={['게임을 분석하면 내가 실수한 장면이 퍼즐로 만들어집니다.', '분석 직후에는 만들어지기까지 잠시 걸릴 수 있습니다.']}
            />
          ) : (
            <EmptyState
              title="아직 퍼즐이 없습니다."
              lines={['게임을 분석하면 상대가 실수한 순간에서 전술 퍼즐이 자동으로 만들어집니다.', '분석 직후에는 만들어지기까지 잠시 걸릴 수 있습니다.']}
            />
          )
        ) : allSolved || !data.puzzle ? (
          <AllSolved
            title={
              isMistake
                ? mistakeFilter
                  ? '이 분류의 실수를 모두 풀었습니다.'
                  : '내 실수를 모두 풀었습니다.'
                : theme
                  ? '이 테마의 퍼즐을 모두 풀었습니다.'
                  : '모든 퍼즐을 풀었습니다.'
            }
            onReplay={() => changeIncludeSolved(true)}
          />
        ) : (
          // 같은 퍼즐이 다시 나와도(하나뿐일 때) seq 가 바뀌면 처음부터
          <PuzzleSolver
            key={`${data.puzzle.id}-${seq}`}
            puzzle={data.puzzle}
            onNext={() => showNext(data.puzzle?.id ?? null)}
            onResult={(outcome, hintUsed) => {
              const puzzleId = data.puzzle?.id
              if (puzzleId) recordAttempt.mutate({ puzzleId, outcome, hintUsed })
            }}
          />
        )}
      </div>
    </div>
  )
}

/** 푼 수 / 전체 + 막대 (전술 — 지금 보는 테마 기준) */
function Progress({ solved, total }: { solved: number; total: number }) {
  return (
    <div className="ml-auto w-full sm:w-48">
      <div className="mb-1.5 flex justify-between text-[13px] tabular-nums">
        <b className="text-win dark:text-win-dark">
          {solved} / {total} 완료
        </b>
        <span className="text-stone-500 dark:text-stone-400">남은 {total - solved}개</span>
      </div>
      <div
        role="progressbar"
        aria-label="풀이 진행률"
        aria-valuenow={solved}
        aria-valuemin={0}
        aria-valuemax={total}
        className="h-1 overflow-hidden rounded-full bg-stone-200 dark:bg-stone-700"
      >
        <div className="h-full rounded-full bg-win dark:bg-win-dark" style={{ width: `${(100 * solved) / total}%` }} />
      </div>
    </div>
  )
}

/** 안 푼 퍼즐이 없을 때 — 푼 퍼즐 다시 풀기 */
function AllSolved({ title, onReplay }: { title: string; onReplay: () => void }) {
  return (
    <div className={`${PANEL} px-8 py-14 text-center`}>
      <span className="mx-auto mb-3 flex h-7 w-7 items-center justify-center rounded-full bg-win text-white dark:bg-win-dark">
        <Icon name="check" className="h-4 w-4" />
      </span>
      <p className="text-[16px] font-bold text-stone-900 dark:text-stone-50">{title}</p>
      <p className="mt-1.5 text-[13px] text-stone-500 dark:text-stone-400">게임을 더 분석하면 새 퍼즐이 생깁니다.</p>
      <div className="mt-5 flex flex-wrap justify-center gap-2">
        <button type="button" onClick={onReplay} className={BTN_PRIMARY}>
          <RetryIcon />
          푼 퍼즐 다시 풀기
        </button>
        <Link to="/games" className={BTN_SECONDARY}>
          내 게임 보러 가기
        </Link>
      </div>
    </div>
  )
}

/** 퍼즐이 하나도 없을 때 — 게임 분석 안내 (lines 는 줄마다) */
function EmptyState({ title, lines }: { title: string; lines: string[] }) {
  return (
    <div className={`${PANEL} px-8 py-14 text-center`}>
      <div className="mx-auto mb-4 w-16 overflow-hidden rounded-[3px] opacity-60">
        <MiniBoard fen="8/8/8/8/8/8/8/8" />
      </div>
      <p className="text-[16px] font-bold text-stone-900 dark:text-stone-50">{title}</p>
      <p className="mt-1.5 text-[13px] leading-6 text-stone-500 dark:text-stone-400">
        {lines.map((line, i) => (
          <span key={line}>
            {i > 0 && <br />}
            {line}
          </span>
        ))}
      </p>
      <Link to="/games" className={`${BTN_PRIMARY} mt-5`}>
        내 게임 보러 가기
      </Link>
    </div>
  )
}
