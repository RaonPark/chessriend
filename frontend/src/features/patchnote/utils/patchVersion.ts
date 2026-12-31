import type { PatchNoteSummary, PatchType } from '../types/patchNote'

export const PATCH_TYPE_LABELS: Record<PatchType, string> = {
  MAJOR: '대규모 업데이트',
  MINOR: '업데이트',
  PATCH: '패치',
}

/** "1.2.1" → "1.2" — 왼쪽 버전 목록을 묶는 단위 */
export function versionGroup(version: string): string {
  return version.split('.').slice(0, 2).join('.')
}

/** 목록(최신부터)을 앞 두 자리로 묶는다. 묶음과 그 안의 순서는 받은 순서 그대로 */
export function groupByMinor(notes: PatchNoteSummary[]): { group: string; notes: PatchNoteSummary[] }[] {
  const groups: { group: string; notes: PatchNoteSummary[] }[] = []
  for (const note of notes) {
    const group = versionGroup(note.version)
    const last = groups.at(-1)
    if (last?.group === group) last.notes.push(note)
    else groups.push({ group, notes: [note] })
  }
  return groups
}

/** "2026-12-12" → "2026.12.12" */
export function formatPatchDate(date: string): string {
  return date.split('-').join('.')
}

/** "2026-12-12" → "12.12" (왼쪽 목록) */
export function formatPatchDateShort(date: string): string {
  return date.split('-').slice(1).join('.')
}
