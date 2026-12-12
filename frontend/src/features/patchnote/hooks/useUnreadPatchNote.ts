import { useEffect } from 'react'
import { usePatchNotes } from '../api/queries'
import { usePatchNoteStore } from '../stores/patchNoteStore'
import { compareVersions } from '../utils/patchVersion'

/**
 * 마지막으로 본 버전보다 새 패치 노트가 있는가 — 상단 메뉴 N 표시.
 * 처음 온 브라우저는 최신 버전을 본 것으로 조용히 기록한다(처음부터 N이 뜨지 않게).
 */
export function useUnreadPatchNote(): boolean {
  const { data: notes } = usePatchNotes()
  const latest = notes?.[0]?.version
  const lastSeenVersion = usePatchNoteStore((s) => s.lastSeenVersion)
  const markSeen = usePatchNoteStore((s) => s.markSeen)

  useEffect(() => {
    if (latest != null && lastSeenVersion == null) markSeen(latest)
  }, [latest, lastSeenVersion, markSeen])

  return latest != null && lastSeenVersion != null && compareVersions(latest, lastSeenVersion) > 0
}
