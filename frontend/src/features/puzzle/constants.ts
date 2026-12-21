import { BTN_PRIMARY, BTN_SECONDARY } from '@/shared/styles/buttonStyles'

/**
 * 퍼즐 카드 아래 버튼 — 한 줄의 버튼은 같은 크기(칸 폭 grid)로 둔다.
 * 퍼즐 풀기(PuzzleSolver)와 분석 보드(PuzzleAnalysis)가 함께 쓴다. 색은 공용 버튼과 같다
 */
export const PUZZLE_PRIMARY_BUTTON = `${BTN_PRIMARY} h-10 w-full whitespace-nowrap px-2`
export const PUZZLE_SECONDARY_BUTTON = `${BTN_SECONDARY} h-10 w-full whitespace-nowrap px-2`
