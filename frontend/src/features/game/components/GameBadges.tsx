import { ChessKing } from '@/shared/components/ChessKing'
import { Icon } from '@/shared/components/Icon'
import { MiniBoard } from './MiniBoard'
import { getOwnerColor, getOwnerOutcome, getResultLabel, type OwnerOutcome } from '../utils/outcome'
import { CP_MAX, OUTCOME_LABELS, OUTCOME_SHORT, OUTCOME_TONE } from '../utils/gameDisplay'
import type { FolderTag, GameResponse, SideAnalysisSummary } from '../types/game'

/*
 * 게임 목록·오프닝 머리판·가져오기 결과가 함께 쓰는 작은 조각들.
 * 시안: docs/mockups/home-ui.html ② 빈티지 플랫 + 결과 표시 ⑤ 보드 일체형 (보드 밑 띠)
 */

/** 결과 표시 (필터 버튼·전적): "승" 글자 아래 짧은 띠. 이름은 감싼 요소가 붙인다 */
export function ResultMark({ outcome }: { outcome: OwnerOutcome }) {
  return (
    <span aria-hidden className={`inline-flex flex-col items-center gap-0.5 text-[12px] font-bold leading-none ${OUTCOME_TONE[outcome]}`}>
      {OUTCOME_SHORT[outcome]}
      <span className="h-1 w-5 rounded-sm bg-current" />
    </span>
  )
}

/**
 * 마지막 장면 썸네일 + 밑의 결과 띠. 내 색이 아래.
 * 소유자 없는 게임(PGN)은 승패를 말할 수 없어 띠를 비워 두고 "백 승"처럼 읽힌다
 */
export function ResultBoard({ game, large = false }: { game: GameResponse; large?: boolean }) {
  const outcome = getOwnerOutcome(game)
  const label = outcome ? OUTCOME_LABELS[outcome] : getResultLabel(game.result)
  return (
    <div title={label} className={`self-center overflow-hidden rounded-[3px] ${large ? 'w-[200px] shadow-md' : 'shadow-sm ring-1 ring-black/5'}`}>
      <MiniBoard fen={game.finalFen} flipped={getOwnerColor(game) === 'black'} />
      <div
        role="img"
        aria-label={label}
        className={`mt-0.5 bg-current ${large ? 'h-2' : 'h-1.5'} ${outcome ? OUTCOME_TONE[outcome] : 'text-transparent'}`}
      />
    </div>
  )
}

/**
 * cp loss 숫자 + 막대 (짧을수록 좋다). 분석 전이면 "—"와 점선.
 * row: 막대 옆에 숫자 (가장 최근 게임·오프닝 머리판), 아니면 숫자 아래 막대 (목록 행)
 */
export function CpMeter({ cp, row = false, width = 'w-[72px]', fill = 'bg-stone-600 dark:bg-stone-300' }: {
  cp: number | null | undefined
  row?: boolean
  width?: string
  fill?: string
}) {
  const height = row ? 'h-1.5' : 'h-1'
  const number = row ? 'text-[14px]' : 'text-[15px]'
  if (cp == null) {
    return (
      <div title="분석 전" className={`${width} ${row ? 'flex items-center gap-2.5' : ''}`}>
        {row && <div className={`flex-1 ${height} rounded-full border border-dashed border-stone-300 dark:border-stone-600`} />}
        <p className={`text-right ${number} font-bold text-stone-300 dark:text-stone-600 ${row ? 'w-8 shrink-0' : ''}`}>—</p>
        {!row && <div className={`mt-1 ${height} rounded-full border border-dashed border-stone-300 dark:border-stone-600`} />}
      </div>
    )
  }
  const bar = (
    <div className={`${row ? 'flex-1' : 'mt-1'} ${height} overflow-hidden rounded-full bg-stone-200 dark:bg-stone-700`}>
      <div className={`h-full rounded-full ${fill}`} style={{ width: `${(Math.min(cp, CP_MAX) / CP_MAX) * 100}%` }} />
    </div>
  )
  const value = (
    <span className={`${row ? 'w-8 shrink-0' : 'block'} text-right ${number} font-bold tabular-nums text-stone-900 dark:text-stone-50`}>{cp}</span>
  )
  return (
    <div title={`cp loss ${cp} — 짧을수록 좋습니다`} className={`${width} ${row ? 'flex items-center gap-2.5' : ''}`}>
      {row ? (
        <>
          {bar}
          {value}
        </>
      ) : (
        <>
          {value}
          {bar}
        </>
      )}
    </div>
  )
}

/** 블런더·실수 개수 — 한 줄씩, 개수는 숫자로 (20개여도 칸 너비가 그대로). 분석 전이면 "—" */
export function ErrorCounts({ side }: { side: SideAnalysisSummary | null | undefined }) {
  if (!side) {
    return (
      <span title="분석 전" className="text-[13px] text-stone-300 dark:text-stone-600">
        —
      </span>
    )
  }
  return (
    <span className="flex w-full flex-col gap-1">
      <ErrorLine mark="??" label="블런더" count={side.blunder} tone="text-blunder dark:text-blunder-dark" />
      <ErrorLine mark="?" label="실수" count={side.mistake} tone="text-mistake dark:text-mistake-dark" />
    </span>
  )
}

function ErrorLine({ mark, label, count, tone }: { mark: string; label: string; count: number; tone: string }) {
  return (
    <span className="flex items-center gap-1.5 whitespace-nowrap text-[12px] leading-none">
      <i aria-hidden className={`w-5 text-center text-[15px] font-[850] leading-none tracking-[-0.08em] ${tone}`}>
        {mark}
      </i>
      <span className="text-stone-600 dark:text-stone-300">{label}</span>
      <b className="ml-auto text-[13px] tabular-nums text-black dark:text-white">{count}</b>
    </span>
  )
}

/** 백 vs 흑 — 왕 그림, 이름, 내 쪽 "나" 표시, 레이팅 (좁으면 레이팅을 숨긴다) */
export function PlayersLine({ game }: { game: GameResponse }) {
  const owner = getOwnerColor(game)
  return (
    <span className="@container flex w-full min-w-0 items-center">
      <Player color="white" player={game.white} mine={owner === 'white'} />
      <span className="shrink-0 px-2 text-[12px] font-medium text-stone-400">vs</span>
      <Player color="black" player={game.black} mine={owner === 'black'} />
    </span>
  )
}

function Player({ color, player, mine }: { color: 'white' | 'black'; player: GameResponse['white']; mine: boolean }) {
  const colorLabel = color === 'white' ? '백' : '흑'
  return (
    <span
      title={`${colorLabel} · ${player.name}${player.rating != null ? ` (${player.rating})` : ''}`}
      className="inline-flex min-w-0 items-center gap-1"
    >
      <KingIcon color={color} />
      <span className="sr-only">{colorLabel} </span>
      <span className="truncate font-semibold text-stone-900 dark:text-stone-100">{player.name}</span>
      {mine && <MeChip />}
      {player.rating != null && (
        <span className="shrink-0 text-[12px] font-normal tabular-nums text-stone-500 @max-[24rem]:hidden dark:text-stone-400">
          {player.rating}
        </span>
      )}
    </span>
  )
}

/** 대국자 왕 그림 — 흑 왕은 다크 모드에서 윤곽을 밝혀 어두운 바탕에 묻히지 않게 */
export function KingIcon({ color }: { color: 'white' | 'black' }) {
  return (
    <span className={`shrink-0 ${color === 'black' ? 'dark:[&_g]:stroke-stone-300' : ''}`}>
      <ChessKing color={color} size={20} />
    </span>
  )
}

export function MeChip() {
  return (
    <span className="shrink-0 rounded bg-board-light/70 px-1 text-[10px] font-bold leading-4 text-board-ink dark:bg-board-dark/30 dark:text-board-light">
      나
    </span>
  )
}

/** 폴더(2개 이상이면 개수)·메모 표시. 메모 내용은 목록에 보이지 않는다 (복기 화면에서) */
export function GameMarks({ folders = [], memo }: { folders?: FolderTag[]; memo?: string | null }) {
  return (
    <>
      {folders.length > 0 && (
        <span
          title={folders.map((f) => f.name).join(', ')}
          aria-label={`폴더 ${folders.map((f) => f.name).join(', ')}`}
          className="inline-flex shrink-0 items-center gap-0.5 text-brand dark:text-brand-dark"
        >
          <Icon name="folder" />
          {folders.length > 1 && <span aria-hidden className="text-[11px] font-bold">{folders.length}</span>}
        </span>
      )}
      {memo && (
        <span title="메모 있음" aria-label="메모 있음" className="inline-flex shrink-0 text-stone-500 dark:text-stone-400">
          <Icon name="note" />
        </span>
      )}
    </>
  )
}

/** 날짜 칸: "4월" 위, "10" 아래. compact는 가져오기 결과처럼 좁은 행 */
export function DateTile({ iso, compact = false }: { iso: string; compact?: boolean }) {
  const date = new Date(iso)
  const month = date.getMonth() + 1
  const day = date.getDate()
  return (
    <div title={`${month}월 ${day}일`} className={`${compact ? 'w-[34px]' : 'w-10'} text-center leading-none`}>
      <p className={`${compact ? 'text-[10px]' : 'text-[11px]'} font-semibold text-stone-400 dark:text-stone-500`}>{month}월</p>
      <p className={`${compact ? 'mt-0.5 text-[17px]' : 'mt-1 text-[22px]'} font-bold tabular-nums text-stone-800 dark:text-stone-100`}>{day}</p>
    </div>
  )
}

/** 체크 표시 (진짜 체크박스는 가려 둔 input — 포커스 링은 peer로 받는다) */
export function CheckMark({ checked }: { checked: boolean }) {
  return (
    <span
      aria-hidden
      className={`inline-flex h-[18px] w-[18px] shrink-0 items-center justify-center rounded-[4px] border-2 peer-focus-visible:ring-2 peer-focus-visible:ring-board-dark ${
        checked
          ? 'border-brand bg-brand text-white dark:border-brand-dark dark:bg-brand-dark dark:text-page-dark'
          : 'border-stone-300 bg-white dark:border-stone-600 dark:bg-transparent'
      }`}
    >
      {checked && <Icon name="check" className="h-3 w-3" />}
    </span>
  )
}
