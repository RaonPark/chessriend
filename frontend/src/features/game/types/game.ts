export type GameSource = 'LICHESS' | 'CHESS_COM' | 'PGN'

export type TimeCategory =
  | 'ULTRABULLET'
  | 'BULLET'
  | 'BLITZ'
  | 'RAPID'
  | 'CLASSICAL'
  | 'CORRESPONDENCE'
  | 'OTHER'

export interface PlayerResponse {
  name: string
  rating: number | null
}

export interface TimeControlResponse {
  time: string
  category: string
}

export interface OpeningResponse {
  eco: string | null
  name: string
}

export interface MoveResponse {
  number: number
  color: 'WHITE' | 'BLACK'
  san: string
  /** 이 수 직후 남은 시계 (ms). PGN에 시계가 없으면 없음 */
  clockMs?: number | null
  /** 이 수에 쓴 시간 (ms) */
  timeSpentMs?: number | null
}

// Analysis / Classification types
export type MoveClassification = 'brilliant' | 'only' | 'blunder' | 'mistake' | 'inaccuracy'

export interface EvalScore {
  cp: number | null
  mate: number | null
}

export interface MoveEvaluation {
  moveIndex: number
  evalBefore: EvalScore
  evalAfter: EvalScore
  cpLoss: number
  classification: MoveClassification | null
}

export interface GameAnalysis {
  evaluations: MoveEvaluation[]
  depth: number
  analyzedAt: string
}

export interface VariationResponse {
  startMoveIndex: number
  moves: string[]
  comment: string
  moveComments: Record<string, string>
  moveArrows?: MoveArrows
  /** 사용자가 !?(흥미로운 수)로 표시한 변형선 내 수 인덱스 */
  interestingMoves?: number[]
}

/** 보드 위 화살표 (react-chessboard Arrow와 같은 모양) */
export interface BoardArrow {
  startSquare: string
  endSquare: string
  color: string
}

/** key: 수 인덱스 (-1 = 시작/분기 포지션), value: 그 수 이후 포지션의 화살표 */
export type MoveArrows = Record<string, BoardArrow[]>

export interface AnnotationResponse {
  moveComments: Record<string, string>
  variations: VariationResponse[]
  analysis?: GameAnalysis
  moveArrows?: MoveArrows
  /** 사용자가 !?(흥미로운 수)로 표시한 메인라인 수 인덱스 */
  interestingMoves?: number[]
}

export interface AnnotationRequest {
  moveComments: Record<string, string>
  variations: VariationResponse[]
  moveArrows: MoveArrows
  interestingMoves: number[]
}

export interface GameDetailResponse {
  id: string
  source: GameSource
  sourceGameId: string
  ownerUsername: string
  white: PlayerResponse
  black: PlayerResponse
  result: string
  timeControl: TimeControlResponse
  opening: OpeningResponse | null
  moves: MoveResponse[]
  annotations: AnnotationResponse
  totalMoves: number
  playedAt: string
  nickname?: string | null
  memo?: string | null
  /** 대국 시작 시계 (ms). 수별 시계가 있는 게임만 */
  initialClockMs?: number | null
}

/** 목록용 분석 요약 (백엔드 GameAnalysisSummary) */
export interface SideAnalysisSummary {
  brilliant: number
  blunder: number
  mistake: number
  inaccuracy: number
  /** 평균 cp loss. 해당 색의 평가가 없으면 null */
  acpl: number | null
}

export interface AnalysisSummaryResponse {
  depth: number
  white: SideAnalysisSummary
  black: SideAnalysisSummary
}

export interface GameResponse {
  id: string
  source: GameSource
  sourceGameId: string
  ownerUsername: string
  white: PlayerResponse
  black: PlayerResponse
  result: string
  timeControl: TimeControlResponse
  opening: OpeningResponse | null
  totalMoves: number
  /** 마지막 수를 둔 뒤의 장면 (목록 썸네일). 수가 없으면 시작 장면 */
  finalFen: string
  playedAt: string
  /** 분석 완료된 게임만 값이 있음 */
  analysisSummary?: AnalysisSummaryResponse | null
  /** 이 게임이 들어 있는 폴더들 */
  folders?: FolderTag[]
  /** 게임 애칭 */
  nickname?: string | null
  /** 게임 전체 메모 (수별 메모와 별개) */
  memo?: string | null
}

export interface GameNote {
  nickname: string | null
  memo: string | null
}

export interface FolderTag {
  id: string
  name: string
}

export interface FolderResponse {
  id: string
  name: string
  gameCount: number
}

/**
 * LNB "오프닝별" 한 패밀리 — 오프닝 이름 "패밀리: 바리에이션, 하위 바리에이션"의 앞 두 단계로 묶은 게임 수.
 * 패밀리·바리에이션 모두 게임 많은 순, 같으면 이름 순 (백엔드 정렬 그대로)
 */
export interface OpeningFamily {
  family: string
  count: number
  /** 마지막 항목이 `variation: null`(기본형)일 수 있다 */
  variations: OpeningVariation[]
}

export interface OpeningVariation {
  /** null = 바리에이션 이름 없이 패밀리 이름만 붙은 게임(기본형) */
  variation: string | null
  count: number
}

/** LNB 오프닝 선택 → 오프닝 조회 파라미터 (목록·머리판 공용) */
export interface OpeningQuery {
  openingFamily?: string
  openingVariation?: string
  openingBase?: boolean
}

/**
 * 오프닝 머리판 (`GET /api/games/openings/summary`, 백엔드 `OpeningSummaryResponse`).
 * 목록의 결과·시간·분석 필터와 상관없이 그 오프닝 전체로 센다.
 */
export interface OpeningSummary {
  family: string
  /** 바리에이션을 골랐을 때만 */
  variation?: string | null
  /** 오프닝 표의 대표 라인. 표에 그 이름이 없으면 없음 */
  line?: { fen: string; moves: string[] } | null
  wins: number
  draws: number
  losses: number
  /** cp loss 평균에 들어간 게임 수 (분석했고 내 쪽을 아는 게임) */
  analyzedCount: number
  /** 게임별 내 쪽 cp loss의 평균. 분석한 게임이 없으면 없음 */
  avgAcpl?: number | null
}

/** 결과 필터 (소유자 관점) */
export type GameOutcomeFilter = 'WIN' | 'LOSS' | 'DRAW'

/** 레이팅 구간 필터. UNRATED = 레이팅 없음 */
export type RatingBand =
  | 'UNDER_1200'
  | 'FROM_1200_TO_1499'
  | 'FROM_1500_TO_1799'
  | 'FROM_1800_TO_2099'
  | 'FROM_2100'
  | 'UNRATED'

export interface GameFilter {
  page?: number
  size?: number
  source?: GameSource
  /** 이 시간 분류 중 하나 (화면의 불릿 버튼은 BULLET·ULTRABULLET 둘을 보낸다) */
  timeCategories?: TimeCategory[]
  outcome?: GameOutcomeFilter
  /** 상대 레이팅 구간 */
  ratingBand?: RatingBand
  /** true면 엔진 분석을 저장한 게임만 */
  analyzed?: boolean
  /** 오프닝 패밀리 (LNB 오프닝별). 바리에이션·기본형은 패밀리와 함께만 보낸다 */
  openingFamily?: string
  /** 패밀리 안의 한 바리에이션 (하위 바리에이션 포함) */
  openingVariation?: string
  /** 바리에이션 이름 없는 게임(기본형)만 */
  openingBase?: boolean
  /** 폴더 (LNB 내 폴더) */
  folderId?: string
}

export interface ImportParams {
  source: GameSource
  username: string
  max?: number
  since?: string
  until?: string
  timeCategory?: TimeCategory
  rated?: boolean
}

/** 지금 게임 분석을 시작할 수 없는 이유 (백엔드 `AnalysisBlockReason`) */
export type AnalysisBlockReason = 'CONCURRENT_LIMIT'

/** 게임 분석을 시작할 수 있는지 (`GET /api/games/{id}/analysis/run/status`, 백엔드 `AnalysisRunStatusResponse`) */
export interface AnalysisRunStatus {
  /** 막힌 이유. 시작할 수 있으면 null */
  blockedBy: AnalysisBlockReason | null
}

/** 가져오기 상태 (`GET /api/games/import/status`, 백엔드 `ImportStatusResponse`) */
export interface ImportStatus {
  /** 이 플랫폼·닉네임으로 마지막으로 가져온 게임 시각(ISO). 기간 없이 가져오면 이 시각 이후만 가져온다 */
  latestGameAt: string | null
  /** 다시 가져올 수 있을 때까지 남은 초. 0이면 바로 가져올 수 있다 */
  cooldownRemainingSeconds: number
}

/** PGN 문자열로 게임 생성 요청. */
export interface CreateGameFromPgnRequest {
  pgn: string
}
