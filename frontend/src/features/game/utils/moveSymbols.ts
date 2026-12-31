import type { MoveClassification } from '../types/game'

/** 수에 붙는 표시의 종류 — 엔진 분류 다섯 가지와, 사용자가 직접 붙이는 !? */
export type MoveMarkKind = MoveClassification | 'interesting'

interface MoveMarkInfo {
  /** 기보 표기 기호 */
  symbol: string
  /** 화면에 쓰는 한국어 이름 — 표기는 docs/patch-notes/GLOSSARY.md를 따른다 */
  koLabel: string
  /** 글자색 (라이트·다크) */
  className: string
  /** 화면 테마와 상관없이 밝은 색 하나 — 크림 바탕인 보드 배지와 평가 그래프 점 */
  lightClassName: string
}

/**
 * 수 분류의 기호·이름·색. 색 값은 index.css의 @theme 토큰이다.
 * 그리는 모양은 MoveMark(줄 안의 딱지)·BoardBadge(보드 배지)·MoveChip(현재 수 칩)이 맡는다.
 */
export const MOVE_SYMBOLS: Record<MoveClassification, MoveMarkInfo> = {
  brilliant: { symbol: '!!', koLabel: '탁월수', className: 'text-brilliant dark:text-brilliant-dark', lightClassName: 'text-brilliant' },
  only: { symbol: '!', koLabel: '유일수', className: 'text-only dark:text-only-dark', lightClassName: 'text-only' },
  blunder: { symbol: '??', koLabel: '블런더', className: 'text-blunder dark:text-blunder-dark', lightClassName: 'text-blunder' },
  mistake: { symbol: '?', koLabel: '실수', className: 'text-mistake dark:text-mistake-dark', lightClassName: 'text-mistake' },
  inaccuracy: { symbol: '?!', koLabel: '부정확한 수', className: 'text-inaccuracy dark:text-inaccuracy-dark', lightClassName: 'text-inaccuracy' },
}

/** 흥미로운 수(!?) — 엔진 분류가 아니라 사용자가 직접 붙이는 표시라 MOVE_SYMBOLS와 분리 */
export const INTERESTING_MARK: MoveMarkInfo = {
  symbol: '!?',
  koLabel: '흥미로운 수',
  className: 'text-interesting dark:text-interesting-dark',
  lightClassName: 'text-interesting',
}

export const MOVE_MARKS: Record<MoveMarkKind, MoveMarkInfo> = { ...MOVE_SYMBOLS, interesting: INTERESTING_MARK }

/** 대국자 바·분석 결과 등 요약 표시 순서 */
export const MOVE_SYMBOL_ORDER: readonly MoveClassification[] = ['brilliant', 'only', 'blunder', 'mistake', 'inaccuracy']
