import { useUnreadPatchNote } from '../hooks/useUnreadPatchNote'

/** 상단 메뉴 **패치 노트** 옆 N — 마지막으로 본 버전보다 새 버전이 있을 때만 */
export function PatchNoteNewBadge() {
  const unread = useUnreadPatchNote()
  if (!unread) return null
  return (
    <span className="rounded-full bg-brand px-1.5 text-[10px] font-bold leading-4 text-white dark:bg-brand-dark dark:text-page-dark">
      <span aria-hidden>N</span>
      <span className="sr-only">새 패치 노트</span>
    </span>
  )
}
