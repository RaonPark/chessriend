/*
 * 버튼 모양 (2026-12 개편 — frontend/DESIGN_SYSTEM.md "버튼").
 * 크기·여백이 다른 곳은 이 문자열 뒤에 클래스를 덧붙인다
 */

/** 주 버튼 — 화면마다 하나 (게임 가져오기, 게임 복기, 가져오기 시작, 다음 퍼즐) */
export const BTN_PRIMARY =
  'inline-flex items-center justify-center gap-1.5 rounded-md bg-brand px-4 py-2 text-[13px] font-bold text-white transition hover:bg-brand-hover disabled:cursor-not-allowed disabled:opacity-50 dark:bg-brand-dark dark:text-page-dark dark:hover:bg-brand-dark-hover'

/** 보조 버튼 — 테두리만 (다시 시도, 필터 초기화) */
export const BTN_SECONDARY =
  'inline-flex items-center justify-center gap-1.5 rounded-md border border-stone-300 bg-white px-3.5 py-2 text-[13px] font-semibold text-stone-700 transition hover:bg-stone-50 disabled:cursor-not-allowed disabled:opacity-50 dark:border-stone-700 dark:bg-transparent dark:text-stone-200 dark:hover:bg-white/[0.06]'

/** 되돌리기 어려운 일을 확정하는 버튼 — 확인 창 안에서만 (구글 연결 끊기) */
export const BTN_DANGER =
  'inline-flex items-center justify-center gap-1.5 rounded-md bg-red-600 px-4 py-2 text-[13px] font-bold text-white transition hover:bg-red-700 disabled:cursor-not-allowed disabled:opacity-50'

/** 아이콘만 있는 버튼 (32×32) — aria-label 필수 */
export const ICON_BTN =
  'inline-flex h-8 w-8 items-center justify-center rounded-md text-stone-500 transition hover:bg-stone-200/60 hover:text-stone-900 dark:text-stone-400 dark:hover:bg-white/[0.06] dark:hover:text-white'

/** 위험한 아이콘 버튼 (폴더 삭제) */
export const ICON_BTN_DANGER =
  'inline-flex h-8 w-8 items-center justify-center rounded-md text-red-600/70 transition hover:bg-red-50 hover:text-red-600 dark:text-red-400/70 dark:hover:bg-red-950/40 dark:hover:text-red-400'
