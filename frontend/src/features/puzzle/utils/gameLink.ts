import type { Puzzle } from '../types/puzzle'

/**
 * 「경기 보러 가기」 주소 — 퍼즐이 나온 게임을 퍼즐 시작 장면(시작 직전 상대 수 뒤)으로 연다.
 * 전술: 실전에서 놓친 퍼즐이면 정답 수순을 line으로 넘겨, 복기 화면이 변형선으로 넣고 저장을 권한다.
 * 내 실수: 최선수부터 엔진 수순(bestLine)을 line으로 넘긴다.
 */
export function puzzleGamePath(puzzle: Puzzle): string {
  const path = `/games/${puzzle.game.id}?move=${puzzle.moveIndex - 1}`
  const line = puzzle.mode === 'MISTAKE' ? puzzle.bestLine : puzzle.foundInGame ? [] : puzzle.solution
  return line.length === 0 ? path : `${path}&line=${line.join(',')}`
}
