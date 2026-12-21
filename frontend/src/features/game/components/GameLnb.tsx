import { useCallback, useState } from 'react'
import { ContextMenu, type ContextMenuItem } from '@/shared/components/ContextMenu'
import { Icon } from '@/shared/components/Icon'
import { NAV_ITEM_ACTIVE, NAV_ITEM_IDLE, NAV_ITEM_MUTED } from '@/shared/styles/navStyles'
import { useFolders, useOpeningGroups } from '../api/queries'
import { useCreateFolder } from '../api/mutations'
import { useFolderEditing } from '../hooks/useFolderEditing'
import { NameDialog } from './NameDialog'
import type { FolderResponse, OpeningFamily } from '../types/game'
import { OPENING_BASE_LABEL, type LnbSelection } from '../utils/gameFilters'

/** 처음에 보이는 오프닝 패밀리 수 — 나머지는 더보기 */
const VISIBLE_OPENINGS = 6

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
  const { requestRename, requestDelete, dialogs } = useFolderEditing({ selection, onSelect })

  const [showAllOpenings, setShowAllOpenings] = useState(false)
  // 바리에이션을 펼친 패밀리. 처음부터 오프닝을 고른 상태로 열리면 그 패밀리를 펼쳐 둔다
  const [expandedFamilies, setExpandedFamilies] = useState<Set<string>>(
    () => new Set(selection.type === 'opening' ? [selection.family] : []),
  )
  const [createOpen, setCreateOpen] = useState(false)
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

  function openFolderMenu(folder: FolderResponse, x: number, y: number) {
    setMenu({
      x,
      y,
      items: [
        { label: '이름 변경', onSelect: () => requestRename(folder) },
        { label: '폴더 삭제', onSelect: () => void requestDelete(folder), danger: true },
      ],
    })
  }

  return (
    <nav aria-label="게임 분류" className="text-[14px]">
      <LnbItem
        label="모든 게임"
        icon={<Icon name="list" className="h-4 w-4 opacity-70" />}
        active={selection.type === 'all'}
        onClick={() => onSelect({ type: 'all' })}
      />

      <SectionHeader title="내 폴더">
        <button
          type="button"
          aria-label="새 폴더 만들기"
          title="새 폴더 만들기"
          onClick={() => setCreateOpen(true)}
          className="rounded px-1 text-[16px] font-normal leading-none text-stone-400 hover:bg-stone-200/60 hover:text-stone-700 dark:hover:bg-white/[0.06] dark:hover:text-stone-200"
        >
          +
        </button>
      </SectionHeader>
      {folders.length === 0 && <p className="px-2.5 py-1 text-[13px] text-stone-400">폴더가 없습니다.</p>}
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
            icon={<Icon name="folder" className="h-4 w-4 shrink-0 text-brand dark:text-brand-dark" />}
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
            className="absolute right-1 top-1/2 hidden -translate-y-1/2 rounded px-1 text-stone-500 hover:bg-stone-200 group-focus-within:block group-hover:block dark:hover:bg-white/10"
          >
            <Icon name="more" />
          </button>
        </div>
      ))}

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
              className="px-2.5 py-1 text-[12px] text-stone-500 hover:text-stone-800 dark:text-stone-400 dark:hover:text-stone-100"
            >
              {showAllOpenings ? '접기' : '더보기'}
            </button>
          )}
        </>
      )}

      {menu && <ContextMenu position={menu} items={menu.items} onClose={closeMenu} />}

      <NameDialog
        open={createOpen}
        title="새 폴더"
        confirmLabel="만들기"
        selectedGameCount={selectedGameIds.length}
        isPending={createFolder.isPending}
        onSubmit={(name, includeSelected) => createFolder.mutateAsync({ name, gameIds: includeSelected ? selectedGameIds : [] })}
        onClose={() => setCreateOpen(false)}
      />
      {dialogs}
    </nav>
  )
}

function SectionHeader({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="flex items-center justify-between px-2.5 pb-1 pt-5 text-[12px] font-bold text-stone-500 dark:text-stone-400">
      {title}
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
            className="flex h-7 w-5 shrink-0 items-center justify-center rounded text-stone-400 hover:bg-stone-200/60 dark:hover:bg-white/[0.06]"
          >
            <Icon name="chevronRight" className={`h-3.5 w-3.5 transition ${open ? 'rotate-90' : ''}`} />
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
        <div role="group" aria-label={`${opening.family} 바리에이션`} className="mb-1 ml-[9px] space-y-0.5 border-l border-stone-200 pl-2 dark:border-stone-700">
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
  item: 'px-2.5 py-1.5 text-[14px]',
  family: 'py-1.5 pl-1.5 pr-2.5 text-[14px]',
  variation: 'px-2 py-1 text-[13px]',
} as const

function LnbItem({ label, count, active, icon, shape = 'item', muted = false, onClick }: {
  label: string
  count?: number
  active: boolean
  icon?: React.ReactNode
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
      className={`flex w-full min-w-0 items-center justify-between gap-2 rounded-md text-left transition ${LNB_ITEM_SHAPE[shape]} ${
        active ? NAV_ITEM_ACTIVE : muted ? NAV_ITEM_MUTED : NAV_ITEM_IDLE
      }`}
    >
      <span className="flex min-w-0 items-center gap-2">
        {icon}
        <span className="truncate">{label}</span>
      </span>
      {/* 공백 텍스트: 접근성 이름이 "Opening 1 20"처럼 띄어 읽히도록 (붙으면 "Opening 120") */}
      {count != null && ' '}
      {count != null && <span className="shrink-0 text-[12px] font-normal tabular-nums text-stone-400 group-hover:invisible">{count}</span>}
    </button>
  )
}
