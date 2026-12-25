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

/** 퍼즐 종류 — 백엔드 PuzzleMode 와 같다. 전술: 상대 실수 직후 / 내 실수: 실전에서 내가 실수하기 직전 */
export type PuzzleMode = 'TACTIC' | 'MISTAKE'

/** 장면 단계 — 백엔드 GamePhase 와 같다 */
export type GamePhase = 'OPENING' | 'MIDDLEGAME' | 'ENDGAME'

/** 퍼즐에 쓰는 수 분류 — 실수(?)·블런더(??). 백엔드 MoveClassifier 문자열의 부분 집합 */
export type MistakeClassification = 'mistake' | 'blunder'

/** 엔진 평가 (백 기준) */
export interface PuzzleEval {
  cp?: number | null
  mate?: number | null
}

/** 두 종류가 같은 뜻으로 쓰는 필드 */
interface PuzzleBase {
  id: string
  /** 시작 포지션 (내 차례) — 전술: 상대 실수 직후 / 내 실수: 내 실수 직전 */
  fen: string
  /** 푸는 쪽 — 보드 방향 */
  color: 'WHITE' | 'BLACK'
  /** 시작 포지션 직전 상대 수 (UCI / SAN) — 전술: 상대의 실수 */
  lastMove: string
  lastMoveSan: string
  /** 정답 UCI 수열. 짝수 인덱스 = 내 수, 홀수 = 상대 응수. 항상 내 수로 끝남 (내 실수: 최선수 한 수) */
  solution: string[]
  /** 실전에서 내가 둔 수 (SAN) — 내 실수: 그 실수 */
  playedSan: string
  foundInGame: boolean
  /** 전술 테마 (풀고 나서 공개). 내 실수는 늘 비어 있다 */
  themes: PuzzleTheme[]
  /** 실전에서 둔 내 수의 메인라인 인덱스 (0-based ply) */
  moveIndex: number
  moveNumber: number
  /** 퍼즐 순간까지의 게임 수순 (SAN, 첫 수부터 시작 포지션 직전 상대 수까지) */
  history: string[]
  game: PuzzleGame
}

/** 전술 퍼즐 — 상대 실수 직후 내 차례에서 시작 */
export interface TacticPuzzle extends PuzzleBase {
  mode: 'TACTIC'
  opponentClassification: MistakeClassification
  playedClassification: null
  phase: null
  goodMoves: string[]
  bestLine: string[]
  answerEval: null
}

/** 내 실수 퍼즐 — 실전에서 내가 실수·블런더를 둔 장면. 그 수 대신 엔진 최선수를 찾는다 */
export interface MistakePuzzle extends PuzzleBase {
  mode: 'MISTAKE'
  opponentClassification: null
  /** 실전에서 둔 내 수의 분류 — 같은 수를 두면 칸 위에 ? / ?? */
  playedClassification: MistakeClassification
  phase: GamePhase
  /** 최선수는 아니지만 실패로 치지 않는 수 (UCI) — 두면 「더 좋은 수가 있습니다」 뒤 되돌린다 */
  goodMoves: string[]
  /** 최선수부터 엔진 수순 (UCI, 최대 10수) — 끝난 뒤 기보, 「경기 보러 가기」 변형선 */
  bestLine: string[]
  /** 최선수 평가 (백 기준) — 결과 카드의 숫자 */
  answerEval: PuzzleEval | null
}

export type Puzzle = TacticPuzzle | MistakePuzzle

/** 퍼즐 결과 — 한 번에 풀어야만 SOLVED (백엔드 PuzzleOutcome 과 같다) */
export type PuzzleOutcome = 'SOLVED' | 'FAILED' | 'REVEALED'

export interface RandomPuzzleResponse {
  /** 낼 퍼즐이 없으면 null — 퍼즐이 아예 없거나(totalCount 0) 다 풀었거나(remainingCount 0) */
  puzzle: Puzzle | null
  /** 퍼즐 수 (고른 종류·테마·분류 기준) */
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

export interface MistakeClassificationCount {
  classification: MistakeClassification
  count: number
  /** 이 방문자가 아직 안 푼 수 */
  remaining: number
}

export interface GamePhaseCount {
  phase: GamePhase
  count: number
  remaining: number
}

/** 내 실수 퍼즐 수 — 전체·종류별(blunder, mistake 순)·장면별(OPENING, MIDDLEGAME, ENDGAME 순, 없으면 0) */
export interface MistakeCountsResponse {
  totalCount: number
  remainingCount: number
  classifications: MistakeClassificationCount[]
  phases: GamePhaseCount[]
}

/** 내 실수 메뉴에서 고른 것 — 한 번에 하나 (null = 모든 실수) */
export type MistakeFilter = { classification: MistakeClassification } | { phase: GamePhase } | null
