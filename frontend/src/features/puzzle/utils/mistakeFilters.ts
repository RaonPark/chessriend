import type { GamePhase, MistakeClassification, MistakeFilter, PuzzleMode } from '../types/puzzle'

/** 「전술 | 내 실수」 세그먼트 */
export const PUZZLE_MODE_LABELS: Record<PuzzleMode, string> = {
  TACTIC: '전술',
  MISTAKE: '내 실수',
}

/** 내 실수 메뉴 「종류별」 — 이름 옆에 기보 기호를 붙인다 (docs/patch-notes/GLOSSARY.md) */
export const MISTAKE_CLASSIFICATION_LABELS: Record<MistakeClassification, { label: string; symbol: string; className: string }> = {
  blunder: { label: '블런더', symbol: '??', className: 'text-blunder dark:text-blunder-dark' },
  mistake: { label: '실수', symbol: '?', className: 'text-mistake dark:text-mistake-dark' },
}

/** 내 실수 메뉴 「장면별」 */
export const GAME_PHASE_LABELS: Record<GamePhase, string> = {
  OPENING: '오프닝',
  MIDDLEGAME: '미들게임',
  ENDGAME: '엔드게임',
}

/** 고른 메뉴 → random 요청의 classification·phase (하나만 채운다) */
export function mistakeFilterParams(filter: MistakeFilter): { classification: MistakeClassification | null; phase: GamePhase | null } {
  if (filter && 'classification' in filter) return { classification: filter.classification, phase: null }
  if (filter && 'phase' in filter) return { classification: null, phase: filter.phase }
  return { classification: null, phase: null }
}

export function isSameMistakeFilter(a: MistakeFilter, b: MistakeFilter): boolean {
  const pa = mistakeFilterParams(a)
  const pb = mistakeFilterParams(b)
  return pa.classification === pb.classification && pa.phase === pb.phase
}
