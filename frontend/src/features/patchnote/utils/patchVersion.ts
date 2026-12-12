import type { PatchNoteSummary, PatchType } from '../types/patchNote'

export const PATCH_TYPE_LABELS: Record<PatchType, string> = {
  MAJOR: '대규모 업데이트',
  MINOR: '업데이트',
  PATCH: '패치',
}

const VERSION_FORMAT = /^(\d+)\.(\d+)\.(\d+)$/

function parseVersion(version: string): [number, number, number] | null {
  const match = VERSION_FORMAT.exec(version.trim())
  return match ? [Number(match[1]), Number(match[2]), Number(match[3])] : null
}

/**
 * a가 b보다 새 버전이면 양수, 같으면 0, 옛 버전이면 음수.
 * 자리마다 숫자로 비교한다(1.10.0 > 1.9.0). 형식이 아닌 값은 어떤 버전보다도 옛 버전으로 본다.
 */
export function compareVersions(a: string, b: string): number {
  const pa = parseVersion(a)
  const pb = parseVersion(b)
  if (!pa || !pb) return (pa ? 1 : 0) - (pb ? 1 : 0)
  for (let i = 0; i < 3; i++) {
    if (pa[i] !== pb[i]) return pa[i] - pb[i]
  }
  return 0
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
