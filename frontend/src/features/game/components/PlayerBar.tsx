import { defaultPieces } from 'react-chessboard'
import { ChessKing } from '@/shared/components/ChessKing'
import type { PlayerBadge } from '../utils/outcome'
import type { SideStats } from '../utils/analysisStats'
import type { CapturedPiece, SideMaterial } from '../utils/material'
import { CpLossHelp } from './AnalysisSummary'
import { MOVE_SYMBOLS, MOVE_SYMBOL_ORDER } from '../utils/moveSymbols'
import { formatClock } from '../utils/clock'

interface PlayerBarProps {
  color: 'white' | 'black'
  name: string
  rating: number | null
  badge: PlayerBadge | null
  /** 분석 완료 후 이 플레이어의 요약 (없으면 표시 안 함) */
  stats: SideStats | null
  /** 현재 포지션에서 이 플레이어의 남은 시계 (ms). 시계 정보가 없으면 null/생략 */
  clockMs?: number | null
  /** 이 플레이어가 둘 차례인지 (시계 강조) */
  isToMove?: boolean
  /** 현재 포지션에서 이 플레이어가 잡은 기물·기물 점수 우세. 없으면 표시 안 함 */
  material?: SideMaterial | null
}

const BADGE_TONE: Record<PlayerBadge['tone'], string> = {
  win: 'bg-win/10 text-win dark:bg-win-dark/15 dark:text-win-dark',
  loss: 'bg-loss/10 text-loss dark:bg-loss-dark/15 dark:text-loss-dark',
  draw: 'bg-stone-100 text-draw dark:bg-white/[0.07] dark:text-draw-dark',
}

// 잡은 기물은 보드와 같은 기물 그림으로 — 백이 잡은 것은 흑 기물, 흑이 잡은 것은 백 기물
const CAPTURED_PIECE_KEY: Record<'white' | 'black', Record<CapturedPiece, string>> = {
  white: { q: 'bQ', r: 'bR', b: 'bB', n: 'bN', p: 'bP' },
  black: { q: 'wQ', r: 'wR', b: 'wB', n: 'wN', p: 'wP' },
}
// 어두운 면에서 흑 기물이 묻히지 않게 밝은 윤곽을 준다 (흑 킹·잡힌 흑 기물)
const DARK_OUTLINE = 'dark:[filter:drop-shadow(0_0_0.6px_#e7e5e4)_drop-shadow(0_0_0.6px_#e7e5e4)]'

/**
 * 대국자 한 줄 (복기 패널 맨 위 — 위가 상대, 아래가 나).
 * 첫 줄: 킹·이름·레이팅·결과·시계 / 둘째 줄: 잡은 기물 · 수 분류 개수 · cp loss
 */
export function PlayerBar({ color, name, rating, badge, stats, clockMs = null, isToMove = false, material = null }: PlayerBarProps) {
  const shownKinds = stats ? MOVE_SYMBOL_ORDER.filter((kind) => stats.counts[kind] > 0) : []
  const hasCaptured = material != null && (material.captured.length > 0 || material.lead > 0)

  return (
    <div data-testid={`player-bar-${color}`} className="px-3.5 py-2">
      <div className="flex items-center gap-1.5">
        {/* 다크 모드의 흑 킹은 어두운 면에 묻히지 않게 밝은 윤곽을 준다 */}
        <span className={`shrink-0 ${color === 'black' ? DARK_OUTLINE : ''}`}>
          <ChessKing color={color} size={20} />
        </span>
        <span className="truncate text-[14px] font-bold text-stone-900 dark:text-stone-50">{name}</span>
        {rating != null && <span className="text-[12px] tabular-nums text-stone-500 dark:text-stone-400">{rating}</span>}
        {badge && (
          <span className={`shrink-0 rounded-full px-1.5 py-px text-[11px] font-bold ${BADGE_TONE[badge.tone]}`}>
            {badge.text}
          </span>
        )}
        {clockMs != null && (
          <span
            data-testid={`player-clock-${color}`}
            aria-label={`남은 시간 ${formatClock(clockMs)}${isToMove ? ' (둘 차례)' : ''}`}
            className={`ml-auto shrink-0 rounded-md px-2 py-0.5 font-mono text-[13px] font-semibold tabular-nums ${
              isToMove
                ? 'bg-brand text-white dark:bg-brand-dark dark:text-page-dark'
                : 'bg-stone-100 text-stone-700 dark:bg-white/[0.07] dark:text-stone-200'
            }`}
          >
            {formatClock(clockMs)}
          </span>
        )}
      </div>

      {(hasCaptured || stats) && (
        <div className="mt-1 flex min-h-5 flex-wrap items-center gap-x-3 gap-y-0.5 pl-[26px]">
          {hasCaptured && (
            <span
              data-testid={`player-captured-${color}`}
              aria-label={`잡은 기물 ${material.captured.length}개${material.lead > 0 ? `, 기물 점수 +${material.lead}` : ''}`}
              className="flex items-center"
            >
              {/* 같은 기물끼리는 겹쳐 묶고, 종류가 바뀌면 띄운다 */}
              <span aria-hidden className={`flex items-center ${color === 'white' ? DARK_OUTLINE : ''}`}>
                {material.captured.map((kind, i) => {
                  const Piece = defaultPieces[CAPTURED_PIECE_KEY[color][kind]]
                  const sameAsPrev = i > 0 && material.captured[i - 1] === kind
                  return (
                    <span key={i} className={`block h-5 w-5 shrink-0 ${i === 0 ? '' : sameAsPrev ? '-ml-[11px]' : '-ml-[3px]'}`}>
                      <Piece />
                    </span>
                  )
                })}
              </span>
              {material.lead > 0 && (
                <span aria-hidden className="ml-1 text-[12px] font-semibold tabular-nums text-stone-500 dark:text-stone-400">
                  +{material.lead}
                </span>
              )}
            </span>
          )}
          {stats && (
            <div className="ml-auto flex items-center gap-2.5 text-[11px] text-stone-500 dark:text-stone-400">
              {/* 0개인 분류는 적지 않는다 (DESIGN_SYSTEM.md — 숫자는 값이 있을 때만) */}
              {shownKinds.map((kind) => (
                <span
                  key={kind}
                  aria-label={`${MOVE_SYMBOLS[kind].label} ${stats.counts[kind]}`}
                  title={MOVE_SYMBOLS[kind].label}
                  className="inline-flex items-baseline gap-0.5"
                >
                  <b className={`font-extrabold italic ${MOVE_SYMBOLS[kind].className}`}>{MOVE_SYMBOLS[kind].symbol}</b>
                  <span className="text-[12px] font-semibold tabular-nums text-stone-900 dark:text-stone-100">{stats.counts[kind]}</span>
                </span>
              ))}
              <span className="inline-flex items-center gap-1">
                cp loss
                <span data-testid={`player-acpl-${color}`} className="text-[12px] font-semibold tabular-nums text-stone-900 dark:text-stone-100">
                  {stats.acpl ?? '-'}
                </span>
                <CpLossHelp />
              </span>
            </div>
          )}
        </div>
      )}
    </div>
  )
}
