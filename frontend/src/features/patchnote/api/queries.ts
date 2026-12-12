import { useQuery } from '@tanstack/react-query'
import { fetchPatchNote, fetchPatchNotes } from './patchNoteApi'
import { patchNoteKeys } from './queryKeys'

/**
 * 버전 목록. 상단 메뉴 N 표시와 꼬리말 현재 버전도 이 목록을 쓴다(모든 화면).
 * 글은 배포할 때만 바뀌므로 한 번 받으면 다시 받지 않는다.
 */
export function usePatchNotes() {
  return useQuery({
    queryKey: patchNoteKeys.list(),
    queryFn: fetchPatchNotes,
    staleTime: Infinity,
  })
}

/** 버전 하나의 글 — 한 번 받은 버전은 다시 받지 않는다 */
export function usePatchNote(version: string) {
  return useQuery({
    queryKey: patchNoteKeys.detail(version),
    queryFn: () => fetchPatchNote(version),
    staleTime: Infinity,
  })
}
