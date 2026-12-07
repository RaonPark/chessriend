import type { GameSource, PlayerResponse, TimeCategory } from '@/features/game/types/game'

/** 전술 테마 — 백엔드 PuzzleTheme 이름과 같다 */
export type PuzzleTheme =
  | 'CHECKMATE'
  | 'DOUBLE_CHECK'
  | 'DISCOVERED_CHECK'
  | 'DISCOVERED_ATTACK'
  | 'FORK'
  | 'HANGING_PIECE'
  | 'ABSOLUTE_PIN'
  | 'RELATIVE_PIN'
  | 'SKEWER'
  | 'X_RAY'
  | 'TRAPPED_PIECE'
  | 'ATTRACTION'
  | 'DEFLECTION'
  | 'CLEARANCE'
  | 'INTERFERENCE'
  | 'INTERMEZZO'
  | 'QUIET_MOVE'
  | 'ZUGZWANG'

/** 퍼즐이 나온 게임 */
export interface PuzzleGame {
  id: string
  source: GameSource
  opponent: PlayerResponse
  timeCategory: TimeCategory
  playedAt: string
  nickname: string | null
}

/** 전술 퍼즐 — 상대 실수 직후 내 차례에서 시작 */
export interface Puzzle {
  id: string
  /** 시작 포지션 (상대 실수 직후, 내 차례) */
  fen: string
  /** 푸는 쪽 — 보드 방향 */
  color: 'WHITE' | 'BLACK'
  /** 상대의 실수 (UCI / SAN) */
  lastMove: string
  lastMoveSan: string
  opponentClassification: 'mistake' | 'blunder'
  /** 정답 UCI 수열. 짝수 인덱스 = 내 수, 홀수 = 상대 응수. 항상 내 수로 끝남 */
  solution: string[]
  /** 실전에서 내가 둔 수 (SAN) */
  playedSan: string
  foundInGame: boolean
  /** 전술 테마 (풀고 나서 공개) */
  themes: PuzzleTheme[]
  /** 실전에서 둔 내 수의 메인라인 인덱스 (0-based ply) */
  moveIndex: number
  moveNumber: number
  /** 퍼즐 순간까지의 게임 수순 (SAN, 첫 수부터 상대의 실수까지) */
  history: string[]
  game: PuzzleGame
}

/** 퍼즐 결과 — 한 번에 풀어야만 SOLVED (백엔드 PuzzleOutcome 과 같다) */
export type PuzzleOutcome = 'SOLVED' | 'FAILED' | 'REVEALED'

export interface RandomPuzzleResponse {
  /** 낼 퍼즐이 없으면 null — 퍼즐이 아예 없거나(totalCount 0) 다 풀었거나(remainingCount 0) */
  puzzle: Puzzle | null
  /** 퍼즐 수 (테마를 골랐으면 그 테마 퍼즐 수) */
  totalCount: number
  /** 그중 이 브라우저(방문자)가 아직 안 푼 수 */
  remainingCount: number
}

export interface PuzzleThemeCount {
  theme: PuzzleTheme
  count: number
  /** 이 방문자가 아직 안 푼 수 */
  remaining: number
}

export interface PuzzleThemeCountsResponse {
  totalCount: number
  remainingCount: number
  /** 모든 테마 (선언 순서, 없는 테마는 0) */
  themes: PuzzleThemeCount[]
}
