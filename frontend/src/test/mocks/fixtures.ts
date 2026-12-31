import type { GameDetailResponse, GameResponse } from '@/features/game/types/game'
import type { PagedResponse } from '@/shared/types/api'
import type {
  GamePhase,
  MistakeClassification,
  MistakeCountsResponse,
  MistakePuzzle,
  PuzzleTheme,
  PuzzleThemeCountsResponse,
  TacticPuzzle,
} from '@/features/puzzle/types/puzzle'
import { PUZZLE_THEMES } from '@/features/puzzle/utils/puzzleThemes'
import type { PatchNote, PatchNoteSummary } from '@/features/patchnote/types/patchNote'
import type { User } from '@/features/auth'

let idCounter = 1

export function createGameResponse(overrides: Partial<GameResponse & GameDetailResponse> = {}): GameResponse & Partial<GameDetailResponse> {
  const id = String(idCounter++)
  return {
    id,
    source: 'LICHESS',
    sourceGameId: `lichess_${id}`,
    ownerUsername: 'testuser',
    white: { name: 'testuser', rating: 1500 },
    black: { name: 'opponent', rating: 1480 },
    result: '1-0',
    timeControl: { time: '10+0', category: 'RAPID' },
    opening: { eco: 'B20', name: 'Sicilian Defense' },
    totalMoves: 35,
    // 1. e4 c5 직후 (목록 썸네일)
    finalFen: 'rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq c6 0 2',
    playedAt: '2025-04-10T12:00:00Z',
    annotations: { moveComments: {}, variations: [] },
    ...overrides,
  }
}

export function createUser(overrides: Partial<User> = {}): User {
  return { id: '1', email: 'alice@example.com', nickname: 'Alice Kim', hasPassword: true, ...overrides }
}

export function createPagedResponse<T>(
  content: T[],
  overrides: Partial<PagedResponse<T>> = {},
): PagedResponse<T> {
  return {
    content,
    page: 0,
    size: 20,
    totalElements: content.length,
    totalPages: 1,
    hasNext: false,
    hasPrevious: false,
    ...overrides,
  }
}

export function resetFixtureCounter() {
  idCounter = 1
}

/** 전술 퍼즐 픽스처 — 기본: 흑 ...Ke8?? 직후 백 Nc7+ Ke7 Nxa8 (포크) */
export function createPuzzle(overrides: Partial<TacticPuzzle> = {}): TacticPuzzle {
  return {
    mode: 'TACTIC',
    id: '7',
    fen: 'r3k3/8/8/3N4/8/8/8/6K1 w - - 1 2',
    color: 'WHITE',
    lastMove: 'f8e8',
    lastMoveSan: 'Ke8',
    opponentClassification: 'blunder',
    solution: ['d5c7', 'e8e7', 'c7a8'],
    playedSan: 'Kf2',
    foundInGame: false,
    themes: ['FORK'],
    moveIndex: 2,
    moveNumber: 2,
    // 퍼즐 순간까지의 게임 수순 (마지막이 상대의 실수). 시작 포지션에서 재생되지 않는 가짜 수순이라 기보는 표시만 된다
    history: ['Nd5', 'Ke8'],
    game: {
      id: '351049825678000128',
      source: 'LICHESS',
      opponent: { name: 'Sukhsahej_1', rating: 1620 },
      timeCategory: 'RAPID',
      playedAt: '2026-11-01T12:00:00Z',
      nickname: null,
    },
    playedClassification: null,
    phase: null,
    goodMoves: [],
    bestLine: [],
    answerEval: null,
    ...overrides,
  }
}

/** 게임 첫 수부터 내 실수 직전까지 (1.e4 … 28.Be5) — 시작 포지션에서 실제로 재생된다 */
const MISTAKE_HISTORY =
  'e4 e5 Nf3 Nc6 Bb5 a6 Bxc6 dxc6 Nxe5 Qd4 Nd3 Qxe4+ Qe2 Qxe2+ Kxe2 Bf5 Re1 O-O-O Kf1 Bxd3+ cxd3 Rxd3 Re8+ Rd8 Rxd8+ Kxd8 d4 Nf6 Bg5 Be7 Nc3 h6 Bh4 g5 Bg3 Re8 h3 Nd5 Re1 Bb4 Rxe8+ Kxe8 Nxd5 cxd5 Bxc7 Kd7 Be5 h5 Bf6 g4 hxg4 hxg4 g3 Ke6 Be5'.split(' ')

/**
 * 내 실수 퍼즐 픽스처 (시안의 장면) — 흑 차례, 실전에서 28...Bd6?(실수).
 * 최선수 28...Kf5(−6.3), 좋은 수 28...f6, 그 밖(예 28...Kd7)은 틀린 수
 */
export function createMistakePuzzle(overrides: Partial<MistakePuzzle> = {}): MistakePuzzle {
  return {
    mode: 'MISTAKE',
    id: '21',
    fen: '8/1p3p2/p3k3/3pB3/1b1P2p1/6P1/PP3P2/5K2 b - - 2 28',
    color: 'BLACK',
    lastMove: 'f6e5',
    lastMoveSan: 'Be5',
    opponentClassification: null,
    solution: ['e6f5'],
    playedSan: 'Bd6',
    foundInGame: false,
    themes: [],
    moveIndex: 55,
    moveNumber: 28,
    history: MISTAKE_HISTORY,
    game: {
      id: '351049825678000200',
      source: 'CHESS_COM',
      opponent: { name: 'rival', rating: 1480 },
      timeCategory: 'BLITZ',
      playedAt: '2026-12-01T12:00:00Z',
      nickname: null,
    },
    playedClassification: 'mistake',
    phase: 'ENDGAME',
    goodMoves: ['f7f6'],
    bestLine: ['e6f5', 'f1e2', 'f5e4', 'e5c7', 'b4e7'],
    answerEval: { cp: -630, mate: null },
    ...overrides,
  }
}

/** 내 실수 퍼즐 수 — 종류별·장면별 [전체, 남은 수] (기본: 아무것도 안 푼 방문자) */
export function createMistakeCounts(
  classifications: Partial<Record<MistakeClassification, [number, number]>> = {},
  phases: Partial<Record<GamePhase, [number, number]>> = {},
): MistakeCountsResponse {
  const kinds = (['blunder', 'mistake'] as const).map((classification) => {
    const [count, remaining] = classifications[classification] ?? [0, 0]
    return { classification, count, remaining }
  })
  return {
    totalCount: kinds.reduce((sum, k) => sum + k.count, 0),
    remainingCount: kinds.reduce((sum, k) => sum + k.remaining, 0),
    classifications: kinds,
    phases: (['OPENING', 'MIDDLEGAME', 'ENDGAME'] as const).map((phase) => {
      const [count, remaining] = phases[phase] ?? [0, 0]
      return { phase, count, remaining }
    }),
  }
}

/**
 * 테마별 퍼즐 수 (한 퍼즐이 여러 테마일 수 있어 totalCount 는 따로 받는다).
 * 남은 수는 기본으로 전체와 같다(아무것도 안 푼 방문자).
 */
export function createPuzzleThemeCounts(
  totalCount: number,
  counts: Partial<Record<PuzzleTheme, number>> = {},
  solved: { remainingCount?: number; remaining?: Partial<Record<PuzzleTheme, number>> } = {},
): PuzzleThemeCountsResponse {
  const themes = (Object.keys(PUZZLE_THEMES) as PuzzleTheme[]).map((theme) => ({
    theme,
    count: counts[theme] ?? 0,
    remaining: solved.remaining?.[theme] ?? counts[theme] ?? 0,
  }))
  return { totalCount, remainingCount: solved.remainingCount ?? totalCount, themes }
}

export function createPatchNoteSummary(overrides: Partial<PatchNoteSummary> = {}): PatchNoteSummary {
  return {
    version: '1.2.0',
    type: 'MINOR',
    date: '2026-12-12',
    title: '오프닝 바리에이션별 보기',
    summary: '오프닝 아래에서 바리에이션별로 게임이 나뉘어요.',
    ...overrides,
  }
}

export function createPatchNote(overrides: Partial<PatchNote> = {}): PatchNote {
  return {
    ...createPatchNoteSummary(overrides),
    content: '## ⚖️ 주요 변경 사항\n\n- `[분석]` 바꿨어요.',
    ...overrides,
  }
}

/** 기본 핸들러의 패치 노트 목록 — 최신부터 (실제 API 순서) */
export const samplePatchNotes: PatchNoteSummary[] = [
  createPatchNoteSummary({ version: '1.2.1', type: 'PATCH', title: '탁월수 판정', summary: '탁월수(`!!`) 판정을 바꿨어요.' }),
  createPatchNoteSummary(),
  createPatchNoteSummary({ version: '1.1.0', date: '2026-12-07', title: '전술 퍼즐', summary: '내가 둔 게임이 퍼즐이 돼요.' }),
]
