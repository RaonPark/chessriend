/*
 * 왼쪽 메뉴(LNB) 항목 색 — 게임 목록·퍼즐·패치 노트가 함께 쓴다 (frontend/DESIGN_SYSTEM.md "왼쪽 메뉴").
 * 모양(여백·글자 크기)은 메뉴마다 다르니 각자 덧붙인다
 */

/** 지금 보고 있는 항목 — 보드 밝은 칸 색 */
export const NAV_ITEM_ACTIVE = 'bg-board-light/60 font-semibold text-board-ink dark:bg-board-dark/25 dark:text-board-light'

export const NAV_ITEM_IDLE = 'text-stone-700 hover:bg-stone-200/60 dark:text-stone-300 dark:hover:bg-white/[0.06]'

/** 흐리게 둘 항목 (기본형처럼 덜 중요한 갈래, 다 푼 테마) */
export const NAV_ITEM_MUTED = 'text-stone-500 hover:bg-stone-200/60 dark:text-stone-500 dark:hover:bg-white/[0.06]'
