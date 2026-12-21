import { useCallback, useState } from 'react'
import { Link } from 'react-router-dom'
import { ContextMenu } from '@/shared/components/ContextMenu'
import { useAddGamesToFolder, useCreateFolder, useRemoveGamesFromFolder, useUpdateGameNote } from '../api/mutations'
import { useFolders } from '../api/queries'
import { NameDialog } from './NameDialog'
import { CheckMark, CpMeter, DateTile, ErrorCounts, GameMarks, PlayersLine, ResultBoard } from './GameBadges'
import { TimeControlChip } from './TimeCategoryIcon'
import { getOwnerColor } from '../utils/outcome'
import { ROW_COLUMNS, openingFamilyOf } from '../utils/gameDisplay'
import type { AnalysisSummaryResponse, GameResponse } from '../types/game'

interface GameListItemProps {
  game: GameResponse
  /** 앞 행과 같은 날이면 날짜 칸을 비운다 */
  hideDate?: boolean
  /** 선택 모드: 행을 누르면 고르고(체크박스) 복기 화면으로 가지 않는다 */
  selecting?: boolean
  selected?: boolean
  onToggleSelect?: () => void
}

const ROW_BASE = 'grid items-center gap-x-5 border-b border-stone-100 px-6 py-3 text-left transition dark:border-stone-800'

/**
 * 게임 목록 한 줄: 날짜 · 마지막 장면(밑의 띠 = 결과) · 이름/대국자/시간/오프닝 · cp loss · 블런더/실수.
 * 우클릭 → 게임 이름 변경 / 폴더에 추가·빼기
 */
export function GameListItem({ game, hideDate = false, selecting = false, selected = false, onToggleSelect }: GameListItemProps) {
  // 우클릭 메뉴 (폴더 목록은 메뉴를 열 때만 조회)
  const [menuPosition, setMenuPosition] = useState<{ x: number; y: number } | null>(null)
  const [newFolderOpen, setNewFolderOpen] = useState(false)
  const [renameOpen, setRenameOpen] = useState(false)
  const updateNote = useUpdateGameNote(game.id)
  const closeMenu = useCallback(() => setMenuPosition(null), [])
  const { data: folders } = useFolders({ enabled: menuPosition !== null })
  const addToFolder = useAddGamesToFolder()
  const removeFromFolder = useRemoveGamesFromFolder()
  const createFolder = useCreateFolder()
  const gameFolderIds = new Set((game.folders ?? []).map((f) => f.id))

  const openMenu = (e: React.MouseEvent) => {
    e.preventDefault()
    setMenuPosition({ x: e.clientX, y: e.clientY })
  }

  const cells = (
    <>
      {hideDate ? <div /> : <DateTile iso={game.playedAt} />}
      <ResultBoard game={game} />
      <GameInfo game={game} />
      <div className="justify-self-end">
        <OwnerCp game={game} />
      </div>
      <div className="pl-2">
        <ErrorCounts side={ownerSide(game, game.analysisSummary)} />
      </div>
    </>
  )

  return (
    <>
      {selecting ? (
        <label
          onContextMenu={openMenu}
          className={`${ROW_BASE} ${ROW_COLUMNS.selecting} cursor-pointer ${
            selected ? 'bg-board-light/40 dark:bg-board-dark/15' : 'hover:bg-stone-50 dark:hover:bg-white/[0.03]'
          }`}
        >
          <input
            type="checkbox"
            checked={selected}
            onChange={() => onToggleSelect?.()}
            aria-label={`${game.nickname ?? `${game.white.name} vs ${game.black.name}`} 선택`}
            className="peer sr-only"
          />
          <CheckMark checked={selected} />
          {cells}
        </label>
      ) : (
        <Link
          to={`/games/${game.id}`}
          onContextMenu={openMenu}
          className={`${ROW_BASE} ${ROW_COLUMNS.normal} hover:bg-stone-50 dark:hover:bg-white/[0.03]`}
        >
          {cells}
        </Link>
      )}
      {menuPosition && (
        <ContextMenu
          position={menuPosition}
          onClose={closeMenu}
          items={[
            { label: '게임 이름 변경', onSelect: () => setRenameOpen(true) },
            { type: 'separator' },
            { type: 'heading', label: '폴더에 추가' },
            // 폴더 목록은 메뉴를 열 때 조회 — 도착하면 채워짐
            ...(folders ?? []).map((folder) => {
              const checked = gameFolderIds.has(folder.id)
              return {
                label: folder.name,
                checked,
                onSelect: () =>
                  (checked ? removeFromFolder : addToFolder).mutate({ folderId: folder.id, gameIds: [game.id] }),
              }
            }),
            { label: '+ 새 폴더…', onSelect: () => setNewFolderOpen(true) },
          ]}
        />
      )}
      <GameRenameDialog game={game} open={renameOpen} onClose={() => setRenameOpen(false)} isPending={updateNote.isPending} onSubmit={(name) => updateNote.mutateAsync({ nickname: name, memo: game.memo ?? null })} />
      <NameDialog
        open={newFolderOpen}
        title="새 폴더"
        confirmLabel="만들기"
        isPending={createFolder.isPending}
        onSubmit={(name) => createFolder.mutateAsync({ name, gameIds: [game.id] })}
        onClose={() => setNewFolderOpen(false)}
      />
    </>
  )
}

/** 이름(있으면) · 대국자 · 시간 · 오프닝 패밀리 · 폴더/메모 표시 */
function GameInfo({ game }: { game: GameResponse }) {
  return (
    <div className="min-w-0">
      {game.nickname ? (
        <>
          <p className="truncate text-[16px] font-bold text-stone-900 dark:text-stone-50">{game.nickname}</p>
          <p className="mt-1 flex min-w-0 items-center text-[14px] text-stone-600 dark:text-stone-300">
            <PlayersLine game={game} />
          </p>
        </>
      ) : (
        <p className="flex min-w-0 items-center text-[16px] text-stone-900 dark:text-stone-50">
          <PlayersLine game={game} />
        </p>
      )}
      <p className="mt-1.5 flex min-w-0 items-center gap-3 text-[13px]">
        <TimeControlChip timeControl={game.timeControl} />
        <span title={game.opening?.name} className="truncate text-stone-500 dark:text-stone-400">
          {game.opening ? openingFamilyOf(game.opening.name) : '오프닝 정보 없음'}
        </span>
        <GameMarks folders={game.folders} memo={game.memo} />
      </p>
    </div>
  )
}

/** 내 쪽 분석 요약. 소유자가 없으면 null */
function ownerSide(game: GameResponse, summary: AnalysisSummaryResponse | null | undefined) {
  const color = getOwnerColor(game)
  return color && summary ? summary[color] : null
}

/** 내 cp loss. 소유자 없는 분석 게임(PGN)은 백·흑 둘 다 */
function OwnerCp({ game }: { game: GameResponse }) {
  const summary = game.analysisSummary
  if (summary && !getOwnerColor(game)) {
    return (
      <p title="cp loss — 짧을수록 좋습니다" className="text-right text-[12px] leading-5 text-stone-500 dark:text-stone-400">
        백 <b className="tabular-nums text-stone-900 dark:text-stone-50">{summary.white.acpl ?? '—'}</b>
        <br />흑 <b className="tabular-nums text-stone-900 dark:text-stone-50">{summary.black.acpl ?? '—'}</b>
      </p>
    )
  }
  return <CpMeter cp={ownerSide(game, summary)?.acpl} />
}

/** 게임 이름 변경 창 (목록 우클릭·가장 최근 게임의 연필 버튼) */
export function GameRenameDialog({ game, open, onClose, onSubmit, isPending }: {
  game: GameResponse
  open: boolean
  onClose: () => void
  onSubmit: (name: string) => Promise<unknown>
  isPending: boolean
}) {
  return (
    <NameDialog
      open={open}
      title="게임 이름 변경"
      confirmLabel="저장"
      fieldLabel="게임 이름"
      maxLength={50}
      initialName={game.nickname ?? ''}
      placeholder="예: 첫 퀸 희생 승리"
      hint="목록과 게임 화면 맨 위에 보입니다 · 비우고 저장하면 이름을 지웁니다 · 최대 50자"
      allowEmpty
      isPending={isPending}
      // 이름·메모를 함께 저장하는 API라 기존 메모를 같이 보냄
      onSubmit={onSubmit}
      onClose={onClose}
    />
  )
}
