import { useCallback, useState } from 'react'
import { ConfirmDialog } from '@/shared/components/ConfirmDialog'
import { ContextMenu, type ContextMenuItem } from '@/shared/components/ContextMenu'
import { useConfirm } from '@/shared/hooks/useConfirm'
import { useFolders, useOpeningGroups } from '../api/queries'
import { useCreateFolder, useDeleteFolder, useRenameFolder } from '../api/mutations'
import { NameDialog } from './NameDialog'
import type { FolderResponse, OpeningFamily } from '../types/game'
import { OPENING_BASE_LABEL, type LnbSelection } from '../utils/gameFilters'

const VISIBLE_OPENINGS = 8

interface GameLnbProps {
  selection: LnbSelection
  onSelect: (selection: LnbSelection) => void
  /** 목록에서 체크한 게임들 — 새 폴더를 만들 때 함께 넣을 수 있음 */
  selectedGameIds: string[]
}

/** 게임 목록 왼쪽 메뉴: 모든 게임 / 내 폴더 / 오프닝별(패밀리 → 바리에이션) */
export function GameLnb({ selection, onSelect, selectedGameIds }: GameLnbProps) {
  const { data: folders = [] } = useFolders()
  const { data: openings = [] } = useOpeningGroups()
  const createFolder = useCreateFolder()
  const renameFolder = useRenameFolder()
  const deleteFolder = useDeleteFolder()
  const { confirm, dialogProps } = useConfirm()

  const [showAllOpenings, setShowAllOpenings] = useState(false)
  // 바리에이션을 펼친 패밀리. 처음부터 오프닝을 고른 상태로 열리면 그 패밀리를 펼쳐 둔다
  const [expandedFamilies, setExpandedFamilies] = useState<Set<string>>(
    () => new Set(selection.type === 'opening' ? [selection.family] : []),
  )
  const [dialog, setDialog] = useState<{ mode: 'create' } | { mode: 'rename'; folder: FolderResponse } | null>(null)
  const [menu, setMenu] = useState<{ x: number; y: number; items: ContextMenuItem[] } | null>(null)
  const closeMenu = useCallback(() => setMenu(null), [])

  const visibleOpenings = showAllOpenings ? openings : openings.slice(0, VISIBLE_OPENINGS)

  function toggleFamily(family: string) {
    setExpandedFamilies((prev) => {
      const next = new Set(prev)
      if (next.has(family)) next.delete(family)
      else next.add(family)
      return next
    })
  }

  /** 패밀리 이름을 누르면 그 패밀리 전체를 고르고 바리에이션도 펼친다 */
  function selectFamily(family: string) {
    onSelect({ type: 'opening', family })
    setExpandedFamilies((prev) => (prev.has(family) ? prev : new Set(prev).add(family)))
  }

  async function handleDelete(folder: FolderResponse) {
    const ok = await confirm({
      title: '폴더 삭제',
      message: `"${folder.name}" 폴더를 삭제할까요? 폴더 안의 게임은 지워지지 않고 "모든 게임"에 남아요.`,
      confirmLabel: '삭제',
      variant: 'danger',
    })
    if (!ok) return
    await deleteFolder.mutateAsync(folder.id)
    if (selection.type === 'folder' && selection.id === folder.id) onSelect({ type: 'all' })
  }

  function openFolderMenu(folder: FolderResponse, x: number, y: number) {
    setMenu({
      x,
      y,
      items: [
        { label: '이름 변경', onSelect: () => setDialog({ mode: 'rename', folder }) },
        { label: '폴더 삭제', onSelect: () => void handleDelete(folder), danger: true },
      ],
    })
  }

  return (
    <nav aria-label="게임 분류" className="space-y-1 rounded-xl border border-amber-200 bg-white p-3 dark:border-gray-700 dark:bg-gray-800">
      <LnbItem label="모든 게임" active={selection.type === 'all'} onClick={() => onSelect({ type: 'all' })} />

      <SectionHeader title="내 폴더">
        <button
          type="button"
          aria-label="새 폴더 만들기"
          onClick={() => setDialog({ mode: 'create' })}
          className="rounded-md border border-amber-200 px-1.5 text-xs font-bold leading-5 text-amber-700 hover:bg-amber-50 dark:border-gray-600 dark:text-amber-400 dark:hover:bg-gray-700"
        >
          +
        </button>
      </SectionHeader>
      {folders.map((folder) => (
        <div
          key={folder.id}
          className="group relative"
          onContextMenu={(e) => {
            e.preventDefault()
            openFolderMenu(folder, e.clientX, e.clientY)
          }}
        >
          <LnbItem
            label={folder.name}
            count={folder.gameCount}
            icon="folder"
            active={selection.type === 'folder' && selection.id === folder.id}
            onClick={() => onSelect({ type: 'folder', id: folder.id, name: folder.name })}
          />
          <button
            type="button"
            aria-label={`${folder.name} 폴더 메뉴`}
            onClick={(e) => {
              const rect = e.currentTarget.getBoundingClientRect()
              openFolderMenu(folder, rect.left, rect.bottom + 4)
            }}
            className="absolute right-1 top-1/2 hidden -translate-y-1/2 rounded px-1.5 text-sm font-bold text-amber-700 hover:bg-amber-100 group-focus-within:block group-hover:block dark:text-amber-400 dark:hover:bg-gray-700"
          >
            ⋯
          </button>
        </div>
      ))}
      <button
        type="button"
        onClick={() => setDialog({ mode: 'create' })}
        className="w-full rounded-lg border border-dashed border-amber-300 px-2.5 py-1.5 text-left text-xs font-medium text-amber-600 transition hover:bg-amber-50 dark:border-gray-600 dark:text-amber-400 dark:hover:bg-gray-700"
      >
        + 새 폴더
      </button>

      {openings.length > 0 && (
        <>
          <SectionHeader title="오프닝별" />
          {visibleOpenings.map((opening) => (
            <OpeningFamilyItem
              key={opening.family}
              opening={opening}
              selection={selection}
              expanded={expandedFamilies.has(opening.family)}
              onToggle={() => toggleFamily(opening.family)}
              onSelectFamily={() => selectFamily(opening.family)}
              onSelectVariation={(variation) => onSelect({ type: 'opening', family: opening.family, variation })}
            />
          ))}
          {openings.length > VISIBLE_OPENINGS && (
            <button
              type="button"
              onClick={() => setShowAllOpenings((v) => !v)}
              className="px-2.5 py-1 text-xs text-gray-500 hover:text-amber-700 dark:text-gray-400 dark:hover:text-amber-400"
            >
              {showAllOpenings ? '접기' : '더보기'}
            </button>
          )}
        </>
      )}

      {menu && <ContextMenu position={menu} items={menu.items} onClose={closeMenu} />}

      <NameDialog
        open={dialog?.mode === 'create'}
        title="새 폴더"
        confirmLabel="만들기"
        selectedGameCount={selectedGameIds.length}
        isPending={createFolder.isPending}
        onSubmit={(name, includeSelected) =>
          createFolder.mutateAsync({ name, gameIds: includeSelected ? selectedGameIds : [] })
        }
        onClose={() => setDialog(null)}
      />
      <NameDialog
        open={dialog?.mode === 'rename'}
        title="폴더 이름 변경"
        confirmLabel="저장"
        initialName={dialog?.mode === 'rename' ? dialog.folder.name : ''}
        isPending={renameFolder.isPending}
        onSubmit={async (name) => {
          if (dialog?.mode !== 'rename') return
          await renameFolder.mutateAsync({ id: dialog.folder.id, name })
          // 선택 중인 폴더면 제목도 새 이름으로
          if (selection.type === 'folder' && selection.id === dialog.folder.id) {
            onSelect({ type: 'folder', id: dialog.folder.id, name })
          }
        }}
        onClose={() => setDialog(null)}
      />
      <ConfirmDialog {...dialogProps} />
    </nav>
  )
}

function SectionHeader({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="flex items-center justify-between px-2.5 pb-1 pt-3">
      <span className="text-[11px] font-bold text-amber-600 dark:text-amber-500">{title}</span>
      {children}
    </div>
  )
}

/**
 * 오프닝 패밀리 한 줄 + 펼친 바리에이션 목록.
 * 이름 붙은 바리에이션이 있을 때만 ▸ 버튼을 둔다(기본형만 있는 패밀리는 펼칠 것이 없음).
 */
function OpeningFamilyItem({ opening, selection, expanded, onToggle, onSelectFamily, onSelectVariation }: {
  opening: OpeningFamily
  selection: LnbSelection
  expanded: boolean
  onToggle: () => void
  onSelectFamily: () => void
  onSelectVariation: (variation: string | null) => void
}) {
  const expandable = opening.variations.some((v) => v.variation !== null)
  const open = expandable && expanded
  const selectedHere = selection.type === 'opening' && selection.family === opening.family

  return (
    <div>
      <div className="flex items-center">
        {expandable ? (
          <button
            type="button"
            aria-expanded={open}
            aria-label={`${opening.family} 바리에이션 ${open ? '접기' : '펼치기'}`}
            onClick={onToggle}
            className="flex h-7 w-5 shrink-0 items-center justify-center rounded text-amber-600 hover:bg-amber-50 dark:text-amber-500 dark:hover:bg-gray-700"
          >
            <svg aria-hidden viewBox="0 0 20 20" fill="currentColor" className={`h-3.5 w-3.5 transition ${open ? 'rotate-90' : ''}`}>
              <path fillRule="evenodd" d="M7.21 14.77a.75.75 0 0 1 .02-1.06L11.17 10 7.23 6.29a.75.75 0 1 1 1.04-1.08l4.5 4.25a.75.75 0 0 1 0 1.08l-4.5 4.25a.75.75 0 0 1-1.06-.02Z" clipRule="evenodd" />
            </svg>
          </button>
        ) : (
          <span aria-hidden className="w-5 shrink-0" />
        )}
        <LnbItem
          label={opening.family}
          count={opening.count}
          shape="family"
          active={selectedHere && selection.variation === undefined}
          onClick={onSelectFamily}
        />
      </div>
      {open && (
        <div role="group" aria-label={`${opening.family} 바리에이션`} className="mb-1 ml-[9px] space-y-0.5 border-l border-amber-200 pl-2 dark:border-gray-600">
          {opening.variations.map(({ variation, count }) => (
            <LnbItem
              key={variation ?? '' /* 기본형 — 바리에이션 이름은 비어 있지 않다 */}
              label={variation ?? OPENING_BASE_LABEL}
              count={count}
              shape="variation"
              muted={variation === null}
              active={selectedHere && selection.variation === variation}
              onClick={() => onSelectVariation(variation)}
            />
          ))}
        </div>
      )}
    </div>
  )
}

const LNB_ITEM_SHAPE = {
  item: 'rounded-lg px-2.5 py-1.5 text-sm',
  family: 'rounded-lg py-1.5 pl-1.5 pr-2.5 text-sm',
  variation: 'rounded-md px-2 py-1 text-[13px]',
} as const

function LnbItem({ label, count, active, icon, shape = 'item', muted = false, onClick }: {
  label: string
  count?: number
  active: boolean
  icon?: 'folder'
  /** item: 일반 줄 / family: ▸ 옆 오프닝 패밀리 / variation: 펼친 바리에이션(작게) */
  shape?: keyof typeof LNB_ITEM_SHAPE
  /** 흐린 글자 (기본형처럼 이름이 아닌 묶음) */
  muted?: boolean
  onClick: () => void
}) {
  return (
    <button
      type="button"
      aria-current={active || undefined}
      onClick={onClick}
      title={label}
      className={`flex w-full min-w-0 items-center justify-between gap-2 text-left transition ${LNB_ITEM_SHAPE[shape]} ${
        active
          ? 'bg-amber-100 font-semibold text-amber-900 dark:bg-gray-700 dark:text-amber-200'
          : muted
            ? 'text-gray-500 hover:bg-amber-50 dark:text-gray-400 dark:hover:bg-gray-700/60'
            : 'text-gray-700 hover:bg-amber-50 dark:text-gray-300 dark:hover:bg-gray-700/60'
      }`}
    >
      <span className="flex min-w-0 items-center gap-2">
        {icon === 'folder' && <span aria-hidden className="inline-block h-2.5 w-3.5 shrink-0 rounded-sm bg-amber-500" />}
        <span className="truncate">{label}</span>
      </span>
      {/* 공백 텍스트: 접근성 이름이 "Opening 1 20"처럼 띄어 읽히도록 (붙으면 "Opening 120") */}
      {count != null && ' '}
      {count != null && <span className="shrink-0 text-xs font-normal text-gray-400 group-hover:invisible">{count}</span>}
    </button>
  )
}
