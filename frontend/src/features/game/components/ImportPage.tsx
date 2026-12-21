import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { Dropdown } from '@/shared/components/Dropdown'
import { Icon } from '@/shared/components/Icon'
import { useConfirm } from '@/shared/hooks/useConfirm'
import { BTN_PRIMARY, BTN_SECONDARY } from '@/shared/styles/buttonStyles'
import { useGameImport } from '../hooks/useGameImport'
import { useImportStatus } from '../hooks/useImportStatus'
import { ImportedGameRow } from './ImportedGameRow'
import { MiniBoard } from './MiniBoard'
import { PgnImportForm } from './PgnImportForm'
import type { GameResponse, GameSource } from '../types/game'

/*
 * 게임 가져오기 — 왼쪽 폼, 오른쪽 가져온 게임 (시안: docs/mockups/redesign-pages-ui.html "가져오기")
 */

type ImportMode = 'ONLINE' | 'PGN'
/** 서버가 보내는 순서 — 마지막 게임 다음부터 이어 받을 때만 오래된 게임부터 온다 */
type ImportOrder = 'oldest' | 'newest'

const PLATFORMS: { value: GameSource; name: string; description: string; placeholder: string; help: string }[] = [
  {
    value: 'LICHESS',
    name: 'Lichess',
    description: '무료 오픈소스 체스 서버',
    placeholder: 'lichess.org 닉네임',
    help: 'lichess.org/@/닉네임 에서 확인할 수 있습니다',
  },
  {
    value: 'CHESS_COM',
    name: 'Chess.com',
    description: '세계 최대 체스 플랫폼',
    placeholder: 'chess.com 닉네임',
    help: 'chess.com/member/닉네임 에서 확인할 수 있습니다',
  },
]

const currentYear = new Date().getFullYear()
const YEARS = Array.from({ length: currentYear - 2010 + 1 }, (_, i) => ({ value: String(currentYear - i), label: `${currentYear - i}년` }))
const MONTHS = Array.from({ length: 12 }, (_, i) => ({ value: String(i + 1), label: `${i + 1}월` }))
const MAX_OPTIONS = [10, 50, 100, 200]

const PANEL = 'overflow-hidden rounded-lg bg-white ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800'
const LABEL = 'text-[13px] font-bold text-stone-800 dark:text-stone-100'
const HELP = 'text-[12px] leading-5 text-stone-500 dark:text-stone-400'
/** 중단 — 주 버튼 자리에 들어가는 위험 버튼 (테두리만) */
const BTN_STOP =
  'inline-flex items-center justify-center gap-1.5 rounded-md border border-loss/50 bg-white px-5 py-2 text-[13px] font-bold text-loss transition hover:bg-loss/5 dark:border-loss-dark/50 dark:bg-transparent dark:text-loss-dark dark:hover:bg-loss-dark/10'

function formatDateTime(iso: string) {
  return new Date(iso).toLocaleString('ko-KR', { year: 'numeric', month: 'long', day: 'numeric', hour: '2-digit', minute: '2-digit' })
}

/** 년·월 → ISO. 끝 시점이면 그 달 마지막 날 23:59:59, 월이 없으면 그 해 전체 */
function buildDate(year: string, month: string, isEnd: boolean): string | undefined {
  if (!year) return undefined
  const y = parseInt(year)
  const m = month ? parseInt(month) : isEnd ? 12 : 1
  if (isEnd) return new Date(y, m, 0, 23, 59, 59).toISOString()
  return new Date(y, m - 1, 1).toISOString()
}

export function ImportPage() {
  const [mode, setMode] = useState<ImportMode>('ONLINE')
  const [pgnGames, setPgnGames] = useState<GameResponse[]>([])
  const [order, setOrder] = useState<ImportOrder>('newest')
  // 탭을 오가도 온라인 가져오기 결과가 남도록 화면이 가진다
  const importer = useGameImport()

  return (
    <div>
      <Link
        to="/games"
        className="inline-flex items-center gap-1 text-[13px] text-stone-500 hover:text-stone-900 dark:text-stone-400 dark:hover:text-white"
      >
        <Icon name="chevronLeft" className="h-3.5 w-3.5" />
        게임 목록
      </Link>
      <h1 className="mb-4 mt-1 text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">게임 가져오기</h1>

      <div className="grid items-start gap-7 lg:grid-cols-[minmax(0,560px)_minmax(0,1fr)]">
        <section className={PANEL}>
          <div className="flex gap-6 border-b border-stone-200 px-6 dark:border-stone-800">
            {([
              { value: 'ONLINE', label: '온라인에서 가져오기' },
              { value: 'PGN', label: 'PGN으로 가져오기' },
            ] as const).map((tab) => (
              <button
                key={tab.value}
                type="button"
                aria-pressed={mode === tab.value}
                onClick={() => setMode(tab.value)}
                className={`-mb-px border-b-2 px-1 py-3 text-[14px] transition ${
                  mode === tab.value
                    ? 'border-brand font-bold text-stone-900 dark:border-brand-dark dark:text-white'
                    : 'border-transparent text-stone-500 hover:text-stone-900 dark:text-stone-400 dark:hover:text-white'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
          {mode === 'PGN' ? (
            <PgnImportForm onCreated={(game) => setPgnGames((prev) => [game, ...prev])} />
          ) : (
            <OnlineImportForm importer={importer} onStarted={setOrder} />
          )}
        </section>

        <section aria-label="가져온 게임">
          {mode === 'PGN' ? <PgnResults games={pgnGames} /> : <OnlineResults importer={importer} order={order} />}
        </section>
      </div>
    </div>
  )
}

type Importer = ReturnType<typeof useGameImport>

function OnlineImportForm({ importer, onStarted }: { importer: Importer; onStarted: (order: ImportOrder) => void }) {
  const [source, setSource] = useState<GameSource>('LICHESS')
  const [username, setUsername] = useState('')
  const [max, setMax] = useState(50)
  const [sinceYear, setSinceYear] = useState('')
  const [sinceMonth, setSinceMonth] = useState('')
  const [untilYear, setUntilYear] = useState('')
  const [untilMonth, setUntilMonth] = useState('')
  const [showPeriod, setShowPeriod] = useState(false)

  const { isImporting, startImport, cancelImport } = importer
  const { latestGameAt, cooldownSeconds } = useImportStatus(source, username)
  // 기간 없이 가져오면 서버가 마지막 게임 다음부터 오래된 순으로 이어 받는다
  const continuesFromLatest = latestGameAt != null && !sinceYear && !untilYear
  const { confirm, dialogProps } = useConfirm()

  const platform = PLATFORMS.find((p) => p.value === source) ?? PLATFORMS[0]

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    if (!username.trim() || cooldownSeconds > 0) return

    const since = buildDate(sinceYear, sinceMonth, false)
    const until = buildDate(untilYear, untilMonth, true)
    if (since && until && new Date(since) > new Date(until)) {
      await confirm({ title: '날짜 오류', message: '시작 시점이 종료 시점보다 뒤에 있습니다.', confirmLabel: '확인' })
      return
    }

    onStarted(continuesFromLatest ? 'oldest' : 'newest')
    startImport({ source, username: username.trim(), max, since, until })
  }

  return (
    <>
      <form onSubmit={handleSubmit} className="space-y-6 p-6">
        <div>
          <p className={`${LABEL} mb-2`}>플랫폼 선택</p>
          <div className="grid grid-cols-2 gap-3">
            {PLATFORMS.map((p) => {
              const on = source === p.value
              return (
                <button
                  key={p.value}
                  type="button"
                  aria-pressed={on}
                  disabled={isImporting}
                  onClick={() => setSource(p.value)}
                  className={`relative rounded-lg border p-3.5 text-left transition disabled:cursor-not-allowed disabled:opacity-60 ${
                    on
                      ? 'border-brand bg-board-light/25 ring-1 ring-brand dark:border-brand-dark dark:bg-board-dark/10 dark:ring-brand-dark'
                      : 'border-stone-200 hover:border-stone-300 dark:border-stone-700 dark:hover:border-stone-600'
                  }`}
                >
                  <span className="block text-[15px] font-bold text-stone-900 dark:text-stone-50">{p.name}</span>
                  <span className="mt-0.5 block text-[12px] text-stone-500 dark:text-stone-400">{p.description}</span>
                  {on && (
                    <span className="absolute right-3 top-3 flex h-5 w-5 items-center justify-center rounded-full bg-brand text-white dark:bg-brand-dark dark:text-page-dark">
                      <Icon name="check" className="h-3 w-3" />
                    </span>
                  )}
                </button>
              )
            })}
          </div>
        </div>

        <div>
          <label htmlFor="import-username" className={`${LABEL} mb-2 block`}>
            {platform.name} 닉네임
          </label>
          <input
            id="import-username"
            type="text"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            disabled={isImporting}
            placeholder={platform.placeholder}
            className="h-10 w-full rounded-md border border-stone-300 bg-white px-3 text-[14px] text-stone-900 outline-none placeholder:text-stone-400 focus:border-brand focus:ring-2 focus:ring-brand/20 disabled:bg-stone-50 disabled:text-stone-500 dark:border-stone-700 dark:bg-page-dark dark:text-stone-100 dark:placeholder:text-stone-500 dark:focus:border-brand-dark dark:focus:ring-brand-dark/20"
          />
          <p className={`${HELP} mt-1.5`}>{platform.help}</p>
          {continuesFromLatest && (
            <p className="mt-2 flex items-center gap-1.5 text-[12px] font-semibold text-brand dark:text-brand-dark">
              <Icon name="clock" className="h-3.5 w-3.5 shrink-0" />
              기간을 고르지 않으면 {formatDateTime(latestGameAt)} 이후 게임만 가져옵니다.
            </p>
          )}
        </div>

        <div>
          <p className={`${LABEL} mb-2`}>가져올 경기 수</p>
          <div className="flex gap-1 rounded-md bg-stone-100 p-0.5 dark:bg-white/[0.06]">
            {MAX_OPTIONS.map((n) => (
              <button
                key={n}
                type="button"
                aria-pressed={max === n}
                disabled={isImporting}
                onClick={() => setMax(n)}
                className={`h-8 flex-1 rounded-[5px] text-[13px] transition disabled:cursor-not-allowed ${
                  max === n
                    ? 'bg-white font-bold text-stone-900 shadow-sm dark:bg-stone-700 dark:text-white'
                    : 'text-stone-600 hover:text-stone-900 dark:text-stone-300 dark:hover:text-white'
                }`}
              >
                최근 {n}경기
              </button>
            ))}
          </div>
          <p className={`${HELP} mt-1.5`}>
            {continuesFromLatest
              ? '마지막으로 가져온 게임 다음부터 순서대로 가져옵니다. 더 남아 있으면 다시 가져올 때 이어서 받습니다.'
              : '최신 경기부터 가져옵니다. 이미 가져온 경기는 자동으로 건너뜁니다.'}
          </p>
        </div>

        <div>
          <button
            type="button"
            aria-expanded={showPeriod}
            onClick={() => setShowPeriod(!showPeriod)}
            className="flex items-center gap-1.5 text-[13px] font-bold text-stone-700 hover:text-stone-950 dark:text-stone-200 dark:hover:text-white"
          >
            <Icon name="chevronRight" className={`h-4 w-4 transition ${showPeriod ? 'rotate-90' : ''}`} />
            <Icon name="calendar" className="h-4 w-4 text-stone-400" />
            기간 지정 <span className="font-normal text-stone-400">(선택사항)</span>
          </button>

          {showPeriod && (
            <div className="mt-3 rounded-lg bg-stone-50 p-4 ring-1 ring-stone-200 dark:bg-white/[0.03] dark:ring-stone-800">
              <div className="grid grid-cols-[1fr_auto_1fr] items-end gap-3">
                <PeriodPicker
                  label="시작"
                  year={sinceYear}
                  month={sinceMonth}
                  disabled={isImporting}
                  onYear={setSinceYear}
                  onMonth={setSinceMonth}
                />
                <span aria-hidden className="pb-2 text-stone-400">~</span>
                <PeriodPicker
                  label="종료"
                  year={untilYear}
                  month={untilMonth}
                  disabled={isImporting}
                  onYear={setUntilYear}
                  onMonth={setUntilMonth}
                />
              </div>
              <p className={`${HELP} mt-3`}>예: 2024년 1월 ~ 2024년 12월 게임만 가져오기. 월을 선택하지 않으면 해당 연도 전체.</p>
            </div>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-3 border-t border-stone-200 pt-5 dark:border-stone-800">
          {isImporting ? (
            <button type="button" onClick={cancelImport} className={BTN_STOP}>
              <Icon name="stop" />
              중단
            </button>
          ) : (
            <button type="submit" disabled={!username.trim() || cooldownSeconds > 0} className={`${BTN_PRIMARY} px-5`}>
              <Icon name="download" />
              가져오기 시작
            </button>
          )}
          {!isImporting && cooldownSeconds > 0 && (
            <p role="status" className="flex items-center gap-1.5 text-[13px] text-stone-500 dark:text-stone-400">
              <Icon name="clock" />
              <span>
                <b className="tabular-nums text-stone-800 dark:text-stone-100">{cooldownSeconds}초</b> 뒤에 다시 가져올 수
                있습니다.
              </span>
            </p>
          )}
        </div>
      </form>
      <ConfirmDialog {...dialogProps} />
    </>
  )
}

function PeriodPicker({ label, year, month, disabled, onYear, onMonth }: {
  label: string
  year: string
  month: string
  disabled: boolean
  onYear: (value: string) => void
  onMonth: (value: string) => void
}) {
  return (
    <div>
      <p className="mb-1.5 text-[12px] font-bold text-stone-500 dark:text-stone-400">{label}</p>
      <div className="grid grid-cols-2 gap-2">
        <Dropdown value={year} placeholder="년도" disabled={disabled} options={YEARS} onChange={onYear} />
        <Dropdown value={month} placeholder="전체" disabled={disabled || !year} options={MONTHS} onChange={onMonth} />
      </div>
    </div>
  )
}

/* ── 오른쪽 칸: 가져온 게임 ───────────────────────────── */

function OnlineResults({ importer, order }: { importer: Importer; order: ImportOrder }) {
  const { isImporting, importedGames, noNewGames, error } = importer

  if (error) {
    return (
      <div className={PANEL}>
        <div role="alert" className="flex items-start gap-2.5 bg-loss/[0.07] px-5 py-4 text-[14px] text-loss dark:bg-loss-dark/10 dark:text-loss-dark">
          <Icon name="alert" className="mt-0.5 h-5 w-5 shrink-0" />
          <div>
            <p className="font-bold">{error}</p>
            <p className="mt-0.5 text-[13px] text-stone-600 dark:text-stone-300">닉네임이 맞는지 확인한 뒤 다시 시도해 주세요.</p>
          </div>
        </div>
      </div>
    )
  }

  if (isImporting || importedGames.length > 0) {
    return (
      <div className={PANEL}>
        <ResultsHead>
          {isImporting ? (
            <>
              <span
                aria-hidden
                className="h-4 w-4 animate-spin rounded-full border-2 border-stone-200 border-t-brand dark:border-stone-700 dark:border-t-brand-dark"
              />
              <span className="font-semibold text-stone-800 dark:text-stone-100">가져오는 중...</span>
              <span className="tabular-nums text-stone-500 dark:text-stone-400">{importedGames.length}개 완료</span>
              <span className="ml-auto text-[12px] text-stone-400">{order === 'oldest' ? '오래된 게임부터' : '최신 게임부터'}</span>
            </>
          ) : (
            <>
              <DoneMark />
              <span className="font-semibold text-stone-800 dark:text-stone-100">
                총 <span className="tabular-nums">{importedGames.length}</span>개 게임을 가져왔습니다.
              </span>
              <Link to="/games" className={`${BTN_SECONDARY} ml-auto py-1.5`}>
                내 게임에서 보기
                <Icon name="arrowRight" className="h-3.5 w-3.5" />
              </Link>
            </>
          )}
        </ResultsHead>
        {importedGames.map((game) => (
          <ImportedGameRow key={game.id} game={game} />
        ))}
        {isImporting && (
          <div aria-hidden className="px-5 py-3">
            <span className="block h-3 w-2/3 animate-pulse rounded bg-stone-100 dark:bg-white/[0.06]" />
          </div>
        )}
      </div>
    )
  }

  if (noNewGames) {
    return (
      <div role="status" className={PANEL}>
        <ResultsHead>
          <DoneMark />
          <span className="font-semibold text-stone-800 dark:text-stone-100">새로 가져올 게임이 없습니다.</span>
          <span className="text-stone-500 dark:text-stone-400">이미 모두 가져온 상태입니다.</span>
        </ResultsHead>
        <p className={`px-5 py-6 ${HELP}`}>
          예전 게임을 더 가져오려면 <b className="text-stone-700 dark:text-stone-200">기간 지정</b>으로 기간을 고르세요.
        </p>
      </div>
    )
  }

  return <ResultsPlaceholder />
}

function PgnResults({ games }: { games: GameResponse[] }) {
  if (games.length === 0) return <ResultsPlaceholder />
  return (
    <div className={PANEL}>
      <ResultsHead>
        <DoneMark />
        <span className="font-semibold text-stone-800 dark:text-stone-100">
          <span className="tabular-nums">{games.length}</span>개 게임을 가져왔습니다.
        </span>
      </ResultsHead>
      {games.map((game) => (
        <ImportedGameRow key={game.id} game={game} />
      ))}
    </div>
  )
}

function ResultsHead({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex flex-wrap items-center gap-2.5 border-b border-stone-200 px-5 py-3.5 text-[14px] dark:border-stone-800">
      {children}
    </div>
  )
}

function DoneMark() {
  return <Icon name="check" className="h-5 w-5 shrink-0 text-win dark:text-win-dark" />
}

function ResultsPlaceholder() {
  return (
    <div className={`${PANEL} flex min-h-[420px] flex-col items-center justify-center px-8 text-center`}>
      <div className="mb-3 w-16 overflow-hidden rounded-[3px] opacity-60">
        <MiniBoard fen="8/8/8/8/8/8/8/8" />
      </div>
      <p className="text-[14px] font-semibold text-stone-700 dark:text-stone-200">가져온 게임이 여기에 하나씩 나옵니다.</p>
      <p className={`${HELP} mt-1`}>게임을 누르면 바로 복기할 수 있습니다.</p>
    </div>
  )
}
