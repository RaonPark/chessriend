/** 버전 종류 — 백엔드 `PatchType`과 1:1 (`be-fe-sync.md`). 버전 숫자에서 정해진다: x.0.0 / x.y.0 / x.y.z */
export type PatchType = 'MAJOR' | 'MINOR' | 'PATCH'

/** 버전 목록 한 줄 (`GET /api/patch-notes`) — 최신 버전부터 온다 */
export interface PatchNoteSummary {
  /** "1.2.1" */
  version: string
  type: PatchType
  /** "2026-12-12" */
  date: string
  /** 업데이트 이름 */
  title: string
  /** 한 줄 예고. 인라인 마크다운(`!!` 등)이 들어 있을 수 있다 */
  summary: string
}

/** 버전 하나의 글 (`GET /api/patch-notes/{version}`) */
export interface PatchNote extends PatchNoteSummary {
  /** 머리(버전·날짜·제목·예고)를 뺀 마크다운 본문 */
  content: string
}
