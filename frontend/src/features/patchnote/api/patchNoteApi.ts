import { apiFetch } from '@/shared/api/apiClient'
import type { PatchNote, PatchNoteSummary } from '../types/patchNote'

/** 모든 버전 — 최신부터, 본문 없이 */
export function fetchPatchNotes(): Promise<PatchNoteSummary[]> {
  return apiFetch<PatchNoteSummary[]>('/api/patch-notes')
}

/** 버전 하나의 글. 없는 버전이면 404 ApiError */
export function fetchPatchNote(version: string): Promise<PatchNote> {
  return apiFetch<PatchNote>(`/api/patch-notes/${encodeURIComponent(version)}`)
}
