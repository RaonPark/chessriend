import { AnalysisSummary } from './AnalysisSummary'
import { GameMemoSection } from './GameNote'
import { formatTimeControl } from '../utils/timeCategory'
import type { GameAnalysis, GameDetailResponse, GameSource } from '../types/game'

interface GameInfoPanelProps {
  game: GameDetailResponse
  analysis: GameAnalysis | null
  onDelete: () => void
  isDeleting: boolean
}

const SOURCE_LABELS: Record<GameSource, string> = {
  CHESS_COM: 'Chess.com',
  LICHESS: 'lichess',
  PGN: 'PGN',
}

function formatDate(iso: string) {
  return new Date(iso).toLocaleDateString('ko-KR', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

/** "경기 정보" 탭: 메타 정보 + 분석 결과 표 + 게임 삭제 */
export function GameInfoPanel({ game, analysis, onDelete, isDeleting }: GameInfoPanelProps) {
  const rows: [string, string][] = [
    ['플랫폼', SOURCE_LABELS[game.source]],
    ['시간 제한', formatTimeControl(game.timeControl)],
    ['오프닝', game.opening ? `${game.opening.name}${game.opening.eco ? ` (${game.opening.eco})` : ''}` : '-'],
    ['총 수', `${game.totalMoves}수`],
    ['대국 날짜', formatDate(game.playedAt)],
  ]

  return (
    <div className="space-y-3">
      <GameMemoSection gameId={game.id} nickname={game.nickname} memo={game.memo} />

      <dl className="divide-y divide-stone-100 rounded-lg px-3 text-[13px] ring-1 ring-stone-200 dark:divide-stone-800 dark:ring-stone-800">
        {rows.map(([label, value]) => (
          <div key={label} className="flex items-start justify-between gap-4 py-2.5">
            <dt className="shrink-0 text-stone-500 dark:text-stone-400">{label}</dt>
            <dd className="text-right font-semibold text-stone-900 dark:text-stone-100">{value}</dd>
          </div>
        ))}
      </dl>

      {analysis && (
        <AnalysisSummary
          analysis={analysis}
          moves={game.moves}
          whiteName={game.white.name}
          blackName={game.black.name}
        />
      )}

      <div className="flex justify-end">
        <button
          onClick={onDelete}
          disabled={isDeleting}
          className="rounded-md border border-red-300 px-3 py-1.5 text-[13px] font-semibold text-red-600 hover:bg-red-50 disabled:opacity-40 dark:border-red-800 dark:text-red-400 dark:hover:bg-red-950/40"
        >
          {isDeleting ? '삭제 중...' : '게임 삭제'}
        </button>
      </div>
    </div>
  )
}
