import { useState } from 'react'
import { Link } from 'react-router-dom'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { useRandomPuzzle } from '../api/queries'
import { useRecordPuzzleAttempt } from '../api/mutations'
import { PuzzleSolver } from './PuzzleSolver'

const PRIMARY_BUTTON =
  'rounded-lg bg-amber-800 px-4 py-2 text-sm font-semibold text-amber-50 transition hover:bg-amber-900 dark:bg-amber-700 dark:hover:bg-amber-600'
const SECONDARY_BUTTON =
  'rounded-lg border border-amber-300 bg-white px-4 py-2 text-sm font-medium text-amber-800 transition hover:bg-amber-100 dark:border-gray-600 dark:bg-gray-800 dark:text-amber-300 dark:hover:bg-gray-700'

/**
 * 전술 퍼즐 페이지 — 내 게임에서 상대가 실수한 순간을 무작위로 낸다.
 * 이 브라우저에서 이미 푼(결과가 정해진) 퍼즐은 다시 내지 않고, 다 풀면 "푼 퍼즐 다시 풀기"를 고를 수 있다.
 * 각 퍼즐의 전술 테마는 풀고 나서 공개한다.
 */
export function PuzzlePage() {
  const [includeSolved, setIncludeSolved] = useState(false)
  // "다음 퍼즐"마다 올려 새 퍼즐을 받는다
  const [seq, setSeq] = useState(0)
  const [exclude, setExclude] = useState<string | null>(null)

  const { data, isLoading, error, refetch } = useRandomPuzzle({ theme: null, includeSolved, seq, exclude })
  const recordAttempt = useRecordPuzzleAttempt()

  function showNext(currentId: string | null) {
    setExclude(currentId)
    setSeq((s) => s + 1)
  }

  function changeIncludeSolved(next: boolean) {
    setIncludeSolved(next)
    setSeq((s) => s + 1)
  }

  const hasNoPuzzles = data != null && data.totalCount === 0
  const allSolved = data != null && data.puzzle == null && data.totalCount > 0

  return (
    <div className="space-y-4">
      {includeSolved && (
        <p className="flex flex-wrap items-center gap-2 text-xs text-gray-500 dark:text-gray-400">
          푼 퍼즐도 함께 나와요.
          <button
            type="button"
            onClick={() => changeIncludeSolved(false)}
            className="font-medium text-amber-700 hover:underline dark:text-amber-400"
          >
            안 푼 퍼즐만 풀기
          </button>
        </p>
      )}

      {isLoading ? (
        <LoadingSpinner />
      ) : error ? (
        <ErrorMessage message="퍼즐을 불러오지 못했습니다." onRetry={() => refetch()} />
      ) : hasNoPuzzles || !data ? (
        <EmptyState />
      ) : allSolved || !data.puzzle ? (
        <AllSolved onReplay={() => changeIncludeSolved(true)} />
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
  )
}

/** 안 푼 퍼즐이 없을 때 — 푼 퍼즐 다시 풀기 */
function AllSolved({ onReplay }: { onReplay: () => void }) {
  return (
    <div className="rounded-xl border border-amber-200 bg-white p-8 text-center shadow-sm dark:border-gray-700 dark:bg-gray-800">
      <p className="text-base font-semibold text-amber-900 dark:text-amber-100">모든 퍼즐을 풀었어요</p>
      <p className="mt-2 text-sm text-gray-500 dark:text-gray-400">게임을 더 분석하면 새 퍼즐이 생겨요.</p>
      <div className="mt-4 flex flex-wrap justify-center gap-2">
        <button type="button" onClick={onReplay} className={PRIMARY_BUTTON}>
          푼 퍼즐 다시 풀기
        </button>
        <Link to="/games" className={SECONDARY_BUTTON}>
          내 게임 보러 가기
        </Link>
      </div>
    </div>
  )
}

function EmptyState() {
  return (
    <div className="rounded-xl border border-amber-200 bg-white p-8 text-center shadow-sm dark:border-gray-700 dark:bg-gray-800">
      <p className="text-base font-semibold text-amber-900 dark:text-amber-100">아직 퍼즐이 없어요</p>
      <p className="mt-2 text-sm text-gray-500 dark:text-gray-400">
        게임을 분석하면 상대가 실수한 순간에서 전술 퍼즐이 자동으로 만들어져요.
        <br />
        분석 직후에는 만들어지기까지 잠시 걸릴 수 있어요.
      </p>
      <Link to="/games" className={`mt-4 inline-block ${PRIMARY_BUTTON}`}>
        내 게임 보러 가기
      </Link>
    </div>
  )
}
