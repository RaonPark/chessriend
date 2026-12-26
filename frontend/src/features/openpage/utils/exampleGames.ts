import type { GameResponse } from '@/features/game'

/** 예시 화면의 가상 게임 — 사용 가이드(docs/guide.md)와 같은 데이터이고 내 닉네임은 alice다 */
interface ExampleGame {
  playedAt: string
  white: [string, number]
  black: [string, number]
  result: string
  time: string
  category: string
  opening: string
  finalFen: string
  nickname?: string
}

function toGame(game: ExampleGame, index: number): GameResponse {
  return {
    id: `example-${index}`,
    source: 'LICHESS',
    sourceGameId: `example-${index}`,
    ownerUsername: 'alice',
    white: { name: game.white[0], rating: game.white[1] },
    black: { name: game.black[0], rating: game.black[1] },
    result: game.result,
    timeControl: { time: game.time, category: game.category },
    opening: { eco: '', name: game.opening },
    totalMoves: 30,
    finalFen: game.finalFen,
    playedAt: game.playedAt,
    nickname: game.nickname ?? null,
  }
}

const ITALIAN = { playedAt: '2026-12-20T12:00:00', white: ['alice', 1524], black: ['bob', 1588], result: '1-0', time: '3+2', category: 'BLITZ', opening: 'Italian Game', finalFen: 'r1bq1b1r/ppp3pp/2n1kn2/3Np3/2B5/8/PPPP1PPP/R1BQK2R' } satisfies ExampleGame
const SICILIAN = { playedAt: '2026-12-19T15:00:00', white: ['carol', 1640], black: ['alice', 1512], result: '0-1', time: '10+0', category: 'RAPID', opening: 'Sicilian Defense', finalFen: '6k1/5ppp/8/8/8/8/5PPP/3r2K1', nickname: '첫 퀸 희생 승리' } satisfies ExampleGame
const RUY_LOPEZ = { playedAt: '2026-12-19T12:00:00', white: ['dave', 1497], black: ['alice', 1520], result: '1-0', time: '5+0', category: 'BLITZ', opening: 'Ruy Lopez', finalFen: '3R2k1/5ppp/8/8/8/8/5PPP/6K1' } satisfies ExampleGame
const QUEENS_GAMBIT = { playedAt: '2026-12-18T12:00:00', white: ['erin', 1702], black: ['alice', 1508], result: '0-1', time: '30+20', category: 'CLASSICAL', opening: "Queen's Gambit Declined", finalFen: '8/5pk1/6p1/p7/1r6/6P1/5PK1/8' } satisfies ExampleGame
const FRENCH = { playedAt: '2026-12-17T12:00:00', white: ['alice', 1515], black: ['frank', 1455], result: '0-1', time: '1+0', category: 'BULLET', opening: 'French Defense', finalFen: '6k1/5p1p/6p1/8/8/6P1/5PKP/3q4' } satisfies ExampleGame
const NAJDORF = { playedAt: '2026-12-16T12:00:00', white: ['grace', 1561], black: ['alice', 1503], result: '0-1', time: '3+0', category: 'BLITZ', opening: 'Sicilian Defense', finalFen: '6k1/5ppp/8/8/8/8/5PPP/3r2K1' } satisfies ExampleGame

/** 내 게임 예시: 최근 게임부터, 내 cp loss·블런더·실수 수와 함께 */
export const LISTED_GAMES = [
  { game: toGame(ITALIAN, 1), cp: 38, blunder: 1, mistake: 1 },
  { game: toGame(SICILIAN, 2), cp: 24, blunder: 0, mistake: 1 },
  { game: toGame(RUY_LOPEZ, 3), cp: 66, blunder: 2, mistake: 2 },
  { game: toGame(QUEENS_GAMBIT, 4), cp: 29, blunder: 0, mistake: 1 },
]

/** 가져오기 예시: 실제처럼 오래된 게임부터 들어온다 */
export const IMPORTED_GAMES = [NAJDORF, FRENCH, QUEENS_GAMBIT, RUY_LOPEZ].map(toGame)
