import type { OwnerOutcome } from './outcome'

/*
 * 게임 목록·오프닝 머리판·가져오기 결과가 함께 쓰는 표시 값.
 * 색은 index.css @theme 토큰 (frontend/DESIGN_SYSTEM.md)
 */

export const OUTCOME_LABELS: Record<OwnerOutcome, string> = { win: '승리', loss: '패배', draw: '무승부' }
export const OUTCOME_SHORT: Record<OwnerOutcome, string> = { win: '승', loss: '패', draw: '무' }

/** 결과 글자·띠 색 (bg-current로 띠를 칠한다) */
export const OUTCOME_TONE: Record<OwnerOutcome, string> = {
  win: 'text-win dark:text-win-dark',
  loss: 'text-loss dark:text-loss-dark',
  draw: 'text-draw dark:text-draw-dark',
}

/** 결과 비율 막대의 칸 색 */
export const OUTCOME_BAR: Record<OwnerOutcome, string> = {
  win: 'bg-win/75 dark:bg-win-dark/70',
  loss: 'bg-loss/75 dark:bg-loss-dark/70',
  draw: 'bg-draw/40 dark:bg-draw-dark/40',
}

/** cp loss 미터의 끝 (넘으면 꽉 찬다) */
export const CP_MAX = 100

/** 같은 날(현지 시간)인지 — 목록에서 앞 행과 같은 날이면 날짜 칸을 비운다 */
export function isSameLocalDay(a: string, b: string): boolean {
  return new Date(a).toDateString() === new Date(b).toDateString()
}

/** "4월 10일" (현지 시간) */
export function formatMonthDay(iso: string): string {
  const date = new Date(iso)
  return `${date.getMonth() + 1}월 ${date.getDate()}일`
}

/** 목록 행·머리 줄의 칸: [선택] 날짜 · 보드 · 게임 · cp loss · 블런더/실수 */
export const ROW_COLUMNS = {
  normal: 'grid-cols-[40px_64px_minmax(0,1fr)_80px_100px]',
  selecting: 'grid-cols-[18px_40px_64px_minmax(0,1fr)_80px_100px]',
} as const

/** "Italian Game: Two Knights Defense, ..." → "Italian Game" */
export function openingFamilyOf(openingName: string): string {
  return openingName.split(': ')[0]
}
