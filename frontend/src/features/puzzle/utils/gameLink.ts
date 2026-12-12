import type { Puzzle } from '../types/puzzle'

/**
 * 「경기 보러 가기」 주소 — 퍼즐이 나온 게임을 퍼즐 시작 장면(상대 실수 직후)으로 연다.
 * 실전에서 놓친 퍼즐이면 정답 수순을 line으로 넘겨, 복기 화면이 변형선으로 넣고 저장을 권한다.
 */
export function puzzleGamePath(puzzle: Pick<Puzzle, 'game' | 'moveIndex' | 'foundInGame' | 'solution'>): string {
  const path = `/games/${puzzle.game.id}?move=${puzzle.moveIndex - 1}`
  return puzzle.foundInGame || puzzle.solution.length === 0 ? path : `${path}&line=${puzzle.solution.join(',')}`
}
