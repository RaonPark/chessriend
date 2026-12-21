import { useCallback, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { LoadingSpinner } from '@/shared/components/LoadingSpinner'
import { ErrorMessage } from '@/shared/components/ErrorMessage'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { ContextMenu } from '@/shared/components/ContextMenu'
import { Icon } from '@/shared/components/Icon'
import { useConfirm } from '@/shared/hooks/useConfirm'
import { BTN_PRIMARY, BTN_SECONDARY, ICON_BTN, ICON_BTN_DANGER } from '@/shared/styles/buttonStyles'
import { useFolders, useGames } from '../api/queries'
import { useAddGamesToFolder, useCreateFolder, useDeleteGames, useDeleteAllGames } from '../api/mutations'
import { useFolderEditing } from '../hooks/useFolderEditing'
import { GameListItem } from './GameListItem'
import { GameFilters } from './GameFilters'
import { GameLnb } from './GameLnb'
import { LatestGameSpotlight } from './LatestGameSpotlight'
import { OpeningHeader } from './OpeningHeader'
import { MiniBoard } from './MiniBoard'
import { CheckMark } from './GameBadges'
import { NameDialog } from './NameDialog'
import { ROW_COLUMNS, isSameLocalDay } from '../utils/gameDisplay'
import {
  EMPTY_FILTERS,
  gameFilterOf,
  hasActiveFilters,
  openingFilterOf,
  selectionTitleParts,
  type GameFilterValue,
  type LnbSelection,
} from '../utils/gameFilters'

const PAGE_SIZE = 20
const START_FEN = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1'

/**
 * 내 게임 (홈). 왼쪽 메뉴(모든 게임·내 폴더·오프닝별) + 판:
 * [가장 최근 게임 | 오프닝 머리판] · 필터 줄(또는 선택 줄) · 목록 · 쪽 넘김.
 * 시안: docs/mockups/home-ui.html ② 빈티지 플랫 + ⑤ 보드 일체형
 */
export function GameListPage() {
  const [page, setPage] = useState(0)
  const [filters, setFilters] = useState<GameFilterValue>(EMPTY_FILTERS)
  const [selection, setSelection] = useState<LnbSelection>({ type: 'all' })
  const [selecting, setSelecting] = useState(false)
  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set())
  const filtered = hasActiveFilters(filters)

  const { data, isLoading, error, refetch } = useGames({
    page,
    size: PAGE_SIZE,
    ...gameFilterOf(filters),
    folderId: selection.type === 'folder' ? selection.id : undefined,
    ...openingFilterOf(selection),
  })

  function handleSelect(next: LnbSelection) {
    setSelection(next)
    setPage(0)
    setSelectedIds(new Set())
  }

  function handleFiltersChange(next: GameFilterValue) {
    setFilters(next)
    setPage(0)
    setSelectedIds(new Set())
  }

  function stopSelecting() {
    setSelecting(false)
    setSelectedIds(new Set())
  }

  const folderEditing = useFolderEditing({ selection, onSelect: handleSelect })
  const titleParts = selectionTitleParts(selection)
  const games = data?.content ?? []
  // 라이브러리가 통째로 비었을 때만 가져오기 안내 (폴더·오프닝·필터로 좁혀 0개면 조건 안내)
  const libraryEmpty = data != null && data.totalElements === 0 && !filtered && selection.type === 'all'

  return (
    <div className="grid grid-cols-1 gap-7 md:grid-cols-[236px_minmax(0,1fr)]">
      <aside className="self-start md:sticky md:top-6">
        <GameLnb selection={selection} onSelect={handleSelect} selectedGameIds={[...selectedIds]} />
      </aside>

      <div className="min-w-0">
        <div className="mb-4 flex items-center justify-between gap-6">
          <div className="flex min-w-0 items-baseline gap-3">
            <h1 className="flex min-w-0 items-baseline gap-2 text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50">
              {titleParts.map((part, i) => {
                const last = i === titleParts.length - 1
                return (
                  <span key={i} className={`flex items-baseline gap-2 ${last ? 'min-w-0' : 'shrink-0'}`}>
                    <span className={last ? 'truncate' : 'text-[18px] font-semibold text-stone-400 dark:text-stone-500'}>{part}</span>
                    {!last && <span aria-hidden className="text-[18px] font-normal text-stone-300 dark:text-stone-600">›</span>}
                  </span>
                )
              })}
            </h1>
            {data && <span className="shrink-0 text-[14px] font-semibold tabular-nums text-stone-400">{data.totalElements}개</span>}
            {selection.type === 'folder' && (
              <span className="flex shrink-0 gap-0.5 pl-1">
                <button type="button" aria-label="폴더 이름 변경" title="폴더 이름 변경" onClick={() => folderEditing.requestRename(selection)} className={ICON_BTN}>
                  <Icon name="pencil" />
                </button>
                <button type="button" aria-label="폴더 삭제" title="폴더 삭제" onClick={() => void folderEditing.requestDelete(selection)} className={ICON_BTN_DANGER}>
                  <Icon name="trash" />
                </button>
              </span>
            )}
          </div>
          <Link to="/import" className={`${BTN_PRIMARY} shrink-0`}>
            게임 가져오기
          </Link>
        </div>

        <div className="overflow-hidden rounded-lg bg-white ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800">
          {isLoading && <LoadingSpinner />}
          {error && <ErrorMessage message="게임 목록을 불러오지 못했습니다." onRetry={() => refetch()} />}
          {libraryEmpty && <EmptyLibrary />}
          {data && !libraryEmpty && (
            <>
              {selection.type === 'all' && page === 0 && !filtered && games[0] && <LatestGameSpotlight game={games[0]} />}
              {selection.type === 'opening' && <OpeningHeader selection={selection} />}

              {selecting ? (
                <SelectionBar
                  pageIds={games.map((g) => g.id)}
                  selectedIds={selectedIds}
                  onChange={setSelectedIds}
                  // 전체 삭제는 필터·폴더와 무관하게 모든 게임을 지우므로, "모든 게임"을 필터 없이 볼 때만
                  canDeleteAll={selection.type === 'all' && !filtered && data.totalElements > 0}
                  totalElements={data.totalElements}
                  onExit={stopSelecting}
                />
              ) : (
                <GameFilters
                  value={filters}
                  onChange={handleFiltersChange}
                  onReset={() => handleFiltersChange(EMPTY_FILTERS)}
                  onStartSelecting={() => setSelecting(true)}
                />
              )}

              {games.length > 0 ? (
                <>
                  <ListHead selecting={selecting} />
                  {games.map((game, i) => (
                    <GameListItem
                      key={game.id}
                      game={game}
                      hideDate={i > 0 && isSameLocalDay(games[i - 1].playedAt, game.playedAt)}
                      selecting={selecting}
                      selected={selectedIds.has(game.id)}
                      onToggleSelect={() =>
                        setSelectedIds((prev) => {
                          const next = new Set(prev)
                          if (next.has(game.id)) next.delete(game.id)
                          else next.add(game.id)
                          return next
                        })
                      }
                    />
                  ))}
                  <Pager
                    page={data.page}
                    totalPages={data.totalPages}
                    totalElements={data.totalElements}
                    hasPrevious={data.hasPrevious}
                    hasNext={data.hasNext}
                    filtered={filtered}
                    onPage={setPage}
                  />
                </>
              ) : (
                <NoMatches folderEmpty={selection.type === 'folder' && !filtered} filtered={filtered} onReset={() => handleFiltersChange(EMPTY_FILTERS)} />
              )}
            </>
          )}
        </div>
      </div>
      {folderEditing.dialogs}
    </div>
  )
}

function ListHead({ selecting }: { selecting: boolean }) {
  return (
    <div
      className={`grid ${selecting ? ROW_COLUMNS.selecting : ROW_COLUMNS.normal} items-center gap-x-5 border-b border-stone-200 px-6 py-2 text-[12px] font-semibold text-stone-500 dark:border-stone-800 dark:text-stone-400`}
    >
      {selecting && <span />}
      <span className="text-center">날짜</span>
      <span className="col-span-2">게임</span>
      <span title="짧을수록 좋습니다" className="justify-self-end">
        cp loss
      </span>
      <span />
    </div>
  )
}

function EmptyLibrary() {
  return (
    <div className="flex flex-col items-center px-6 py-20 text-center">
      <MiniBoard fen={START_FEN} className="mb-6 w-28 rounded-[3px] opacity-70 shadow-sm" />
      <p className="text-[18px] font-bold text-stone-900 dark:text-stone-50">아직 가져온 게임이 없습니다.</p>
      <p className="mt-1.5 text-[14px] text-stone-500 dark:text-stone-400">lichess나 chess.com 닉네임으로 내 게임을 가져올 수 있습니다.</p>
      <Link to="/import" className={`${BTN_PRIMARY} mt-6`}>
        게임 가져오기
      </Link>
    </div>
  )
}

function NoMatches({ folderEmpty, filtered, onReset }: { folderEmpty: boolean; filtered: boolean; onReset: () => void }) {
  if (folderEmpty) {
    return (
      <div className="px-6 py-16 text-center text-stone-500 dark:text-stone-400">
        <p className="text-[15px] font-semibold text-stone-700 dark:text-stone-200">이 폴더에 아직 게임이 없습니다.</p>
        <p className="mt-1.5 text-[13px]">모든 게임에서 게임을 선택한 뒤 폴더에 추가로 넣을 수 있습니다.</p>
      </div>
    )
  }
  return (
    <div className="px-6 py-16 text-center text-[14px] text-stone-500 dark:text-stone-400">
      <p>조건에 맞는 게임이 없습니다.</p>
      {filtered && (
        <button type="button" onClick={onReset} className={`${BTN_SECONDARY} mt-4`}>
          <Icon name="reset" />
          필터 초기화
        </button>
      )}
    </div>
  )
}

/** 쪽 넘김: "N개 중 1–20"(또는 "조건에 맞는 게임 N개") · 이전 · 쪽 번호(앞뒤 2쪽) · 다음 */
function Pager({ page, totalPages, totalElements, hasPrevious, hasNext, filtered, onPage }: {
  page: number
  totalPages: number
  totalElements: number
  hasPrevious: boolean
  hasNext: boolean
  filtered: boolean
  onPage: (page: number) => void
}) {
  const from = page * PAGE_SIZE + 1
  const to = Math.min((page + 1) * PAGE_SIZE, totalElements)
  const first = Math.max(0, Math.min(page - 2, totalPages - 5))
  const pages = Array.from({ length: Math.min(5, totalPages) }, (_, i) => first + i)

  return (
    <nav aria-label="쪽" className="flex items-center justify-between px-6 py-4 text-[13px] text-stone-500 dark:text-stone-400">
      <span className="tabular-nums">{filtered ? `조건에 맞는 게임 ${totalElements}개` : `${totalElements}개 중 ${from}–${to}`}</span>
      <div className="flex items-center gap-1">
        <button
          type="button"
          disabled={!hasPrevious}
          onClick={() => onPage(page - 1)}
          className="rounded-md px-3 py-1.5 font-semibold text-stone-800 hover:bg-stone-100 disabled:font-normal disabled:opacity-40 disabled:hover:bg-transparent dark:text-stone-100 dark:hover:bg-white/[0.06]"
        >
          이전
        </button>
        {pages.map((p) => (
          <button
            key={p}
            type="button"
            aria-current={p === page ? 'page' : undefined}
            onClick={() => onPage(p)}
            className={`h-8 min-w-8 rounded-md px-2 tabular-nums ${
              p === page
                ? 'bg-board-light/60 font-bold text-board-ink dark:bg-board-dark/25 dark:text-board-light'
                : 'hover:bg-stone-100 dark:hover:bg-white/[0.06]'
            }`}
          >
            {p + 1}
          </button>
        ))}
        <button
          type="button"
          disabled={!hasNext}
          onClick={() => onPage(page + 1)}
          className="rounded-md px-3 py-1.5 font-semibold text-stone-800 hover:bg-stone-100 disabled:font-normal disabled:opacity-40 disabled:hover:bg-transparent dark:text-stone-100 dark:hover:bg-white/[0.06]"
        >
          다음
        </button>
      </div>
    </nav>
  )
}

/** 선택 모드 줄: 이 페이지 전체 선택 · N개 선택 · 폴더에 추가 · 삭제 · (전체 삭제) · 선택 해제 */
function SelectionBar({ pageIds, selectedIds, onChange, canDeleteAll, totalElements, onExit }: {
  pageIds: string[]
  selectedIds: Set<string>
  onChange: (ids: Set<string>) => void
  canDeleteAll: boolean
  totalElements: number
  onExit: () => void
}) {
  const deleteGames = useDeleteGames()
  const deleteAll = useDeleteAllGames()
  const addToFolder = useAddGamesToFolder()
  const createFolder = useCreateFolder()
  const { confirm, dialogProps } = useConfirm()
  const [folderMenu, setFolderMenu] = useState<{ x: number; y: number } | null>(null)
  const [newFolderOpen, setNewFolderOpen] = useState(false)
  const folderButtonRef = useRef<HTMLButtonElement>(null)
  const closeFolderMenu = useCallback(() => setFolderMenu(null), [])
  const { data: folders } = useFolders({ enabled: folderMenu !== null })

  const selectedList = [...selectedIds]
  const count = selectedIds.size
  const pageAllSelected = pageIds.length > 0 && pageIds.every((id) => selectedIds.has(id))
  const isDeleting = deleteGames.isPending || deleteAll.isPending

  function togglePage() {
    const next = new Set(selectedIds)
    pageIds.forEach((id) => (pageAllSelected ? next.delete(id) : next.add(id)))
    onChange(next)
  }

  async function handleDelete() {
    const ok = await confirm({
      title: '게임 삭제',
      message: `선택한 ${count}개 게임을 삭제하시겠습니까?`,
      confirmLabel: '삭제',
      variant: 'danger',
    })
    if (ok) deleteGames.mutate(selectedList, { onSuccess: () => onChange(new Set()) })
  }

  async function handleDeleteAll() {
    const ok = await confirm({
      title: '전체 삭제',
      message: `전체 ${totalElements}개 게임을 모두 삭제하시겠습니까? 이 작업은 되돌릴 수 없습니다.`,
      confirmLabel: '전체 삭제',
      variant: 'danger',
    })
    if (ok) deleteAll.mutate(undefined, { onSuccess: () => onChange(new Set()) })
  }

  const action = 'inline-flex items-center gap-1.5 rounded-md px-2 py-1 font-semibold hover:bg-white/60 disabled:opacity-40 disabled:hover:bg-transparent dark:hover:bg-white/[0.06]'

  return (
    <div className="flex flex-wrap items-center gap-2 border-b border-stone-200 bg-board-light/35 px-6 py-2 text-[13px] dark:border-stone-800 dark:bg-board-dark/15">
      <label title="이 페이지 전체 선택" className="mr-1 inline-flex cursor-pointer">
        <input type="checkbox" checked={pageAllSelected} onChange={togglePage} aria-label="이 페이지 전체 선택" className="peer sr-only" />
        <CheckMark checked={pageAllSelected} />
      </label>
      <b className="mr-2 tabular-nums text-stone-900 dark:text-stone-50">{count}개 선택</b>
      <button
        ref={folderButtonRef}
        type="button"
        disabled={count === 0}
        onClick={() => {
          const rect = folderButtonRef.current?.getBoundingClientRect()
          setFolderMenu({ x: rect?.left ?? 0, y: (rect?.bottom ?? 0) + 4 })
        }}
        className={`${action} text-stone-700 dark:text-stone-200`}
      >
        <Icon name="folderPlus" />
        폴더에 추가
      </button>
      <button type="button" disabled={count === 0 || isDeleting} onClick={() => void handleDelete()} className={`${action} text-red-600 dark:text-red-400`}>
        <Icon name="trash" />
        {isDeleting ? '삭제 중…' : '삭제'}
      </button>
      <span className="ml-auto flex items-center gap-1">
        {canDeleteAll && (
          <button
            type="button"
            disabled={isDeleting}
            onClick={() => void handleDeleteAll()}
            className="rounded-md px-2 py-1 text-red-600/80 hover:text-red-600 disabled:opacity-40 dark:text-red-400/80 dark:hover:text-red-400"
          >
            전체 삭제
          </button>
        )}
        <button
          type="button"
          aria-label="선택 해제"
          title="선택 해제"
          onClick={onExit}
          className="inline-flex h-7 w-7 items-center justify-center rounded-md text-stone-600 hover:bg-white/60 dark:text-stone-300 dark:hover:bg-white/[0.06]"
        >
          <Icon name="x" />
        </button>
      </span>

      {folderMenu && folders && (
        <ContextMenu
          position={folderMenu}
          title={`${count}개를 폴더에 추가`}
          onClose={closeFolderMenu}
          items={[
            ...folders.map((folder) => ({
              label: folder.name,
              onSelect: () => addToFolder.mutate({ folderId: folder.id, gameIds: selectedList }),
            })),
            { label: '+ 새 폴더…', onSelect: () => setNewFolderOpen(true) },
          ]}
        />
      )}
      <NameDialog
        open={newFolderOpen}
        title="새 폴더"
        confirmLabel="만들기"
        selectedGameCount={count}
        isPending={createFolder.isPending}
        onSubmit={(name, includeSelected) => createFolder.mutateAsync({ name, gameIds: includeSelected ? selectedList : [] })}
        onClose={() => setNewFolderOpen(false)}
      />
      <ConfirmDialog {...dialogProps} />
    </div>
  )
}
