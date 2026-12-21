# game.port

## 역할

도메인/애플리케이션과 외부 세계 사이의 **경계 인터페이스(Ports)**. 구현은 `adapter`에, 사용은 `application`에 있다. 포트 자체는 인터페이스만 정의하며 프레임워크에 의존하지 않는다.

- **`in/`** — Inbound Port: 애플리케이션이 제공하는 UseCase 계약. Controller가 호출.
- **`out/`** — Outbound Port: 애플리케이션이 필요로 하는 외부 능력. 어댑터가 구현.

## port/in (UseCase 인터페이스)

| 인터페이스 | 대표 메서드 | 역할 |
| --- | --- | --- |
| `ImportGameUseCase` | `importGames(source, criteria): Flow<Game>`, `getImportStatus(source, username): ImportStatus` | 외부 API에서 게임 가져와 저장(스트리밍) / 마지막 게임 시각·남은 쿨다운 |
| `CreateGameFromPgnUseCase` | `createFromPgn(command): Game` (`suspend`) | PGN 붙여넣기로 게임 생성. `CreateGameFromPgnCommand` 입력 |
| `GetGameUseCase` | `getGame`, `getGames(page, size, criteria: GameSearchCriteria)`, `finalFenOf(game)`(마지막 장면), `getOpeningGroups`(패밀리 → 변화 2단계 게임 수), `deleteGame`/`deleteGames`/`deleteAllGames`, `updateAnnotations`, `updateNote(id, nickname, memo)` | 조회·검색·페이징·삭제·주석·애칭/메모 갱신 |
| `GetOpeningSummaryUseCase` | `getOpeningSummary(filter: OpeningFilter): OpeningSummary` | 오프닝 머리판 (수순·전적·cp loss 평균) |
| `GetGameAnalysisUseCase` | `getAnalysis(gameId)`, `findAnalysis(gameId)`, `findSummaries(gameIds)` | 분석 조회(strict / nullable) + 목록용 요약 일괄 조회 |
| `ManageFolderUseCase` | `getFolders`, `createFolder(name, gameIds)`, `renameFolder`, `deleteFolder`, `addGames`/`removeGames`, `findFoldersOfGames(gameIds)` | 폴더 관리 + 목록의 폴더 태그 |
| `RunGameAnalysisUseCase` | `runAnalysis(gameId): Flow<AnalysisProgress>` | 백엔드 Stockfish 분석 실행(진행률 스트림) |
| `GeneratePuzzlesUseCase` | `generateForGame(gameId): Int` (`suspend`) | 분석된 게임에서 전술 퍼즐 생성(게임 퍼즐 통째로 교체) |
| `SchedulePuzzleGenerationUseCase` | `schedule(gameId)` | 퍼즐 생성을 백그라운드 큐에 예약(분석 저장 직후 호출, 즉시 반환) |
| `GetPuzzleUseCase` | `getRandom(filter: PuzzleFilter)`, `count(theme, visitorId)`, `countByTheme(visitorId)` | 무작위 퍼즐(직전 퍼즐 회피·테마 필터·방문자가 푼 퍼즐 제외) + 전체/안 푼 퍼즐 수 |
| `RecordPuzzleAttemptUseCase` | `record(attempt)` (`suspend`) | 풀이 결과 기록 — 방문자·퍼즐당 첫 결과만 남김 |
| `SaveGameAnalysisUseCase` | `saveAnalysis(gameId, analysis): GameAnalysisData` (`suspend`) | 분석 결과 저장 |

> 가져오기 조건은 `GameFetchCriteria`(username, since/until, max, timeCategory, rated, color, vs, oldestFirst — 새 게임만 가져오기의 오래된 순 이어 받기), 목록 검색 조건은 도메인 `GameSearchCriteria`를 사용한다.

## port/out (외부 의존 인터페이스)

| 인터페이스 | 대표 메서드 | 구현 어댑터 |
| --- | --- | --- |
| `GameRepository` | `save`, `findById`, `findAll(offset, limit, criteria): Flow<Game>`, `count(criteria)`, `countByOpening`, `countOutcomes(opening)`(소유자 관점 승·무·패), `findAnalyzedOwnerColors(opening)`(분석한 게임 → 소유자 색), `existsBySourceGameId`, `findLatestPlayedAt(source, ownerUsername)`(닉네임 대소문자 무시), `updateAnnotations`, `updateNote`, `updateOpening(id, opening)`, `delete*` | `persistence/GamePersistenceAdapter` |
| `GameAnalysisRepository` | `save(gameId, analysis)`, `findByGameId`, `findByGameIds(ids)`, `existsByGameId`, `deleteByGameId` | `persistence/GameAnalysisPersistenceAdapter` |
| `FolderRepository` | `insert`, `findById`, `existsByName(name, excludeId)`, `findAllWithCounts`, `rename`, `delete`, `addGames`/`removeGames`, `findFoldersByGameIds` | `persistence/FolderPersistenceAdapter` |
| `ChessGameClient` | `fetchGames(criteria): Flow<Game>`, `source: GameSource` | `client/LichessClient`, `client/ChessComClient` |
| `ChessRules` | `parsePgn(pgn): ParsedPgn`, `reconstructFens(sans)`, `analyzeMove(fen, san): MoveContext?`, `applyUci(fen, uci): String?`, `isGameOver(fen)`, `materialDiff(fen, color)`, `hasMaximumCastlingRights(fen)`, `nonMatingMoves(fen)` | `chess/ChesslibAdapter` |
| `PuzzleRepository` | `replaceForGame(gameId, puzzles)`(+ 생성 완료 표시, 같은 수의 퍼즐은 ID 유지), `findRandom(filter)`, `existsById(id)`, `count(theme, visitorId): PuzzleCount`, `countByTheme(visitorId)`, `findGameIdsPendingGeneration()` | `persistence/PuzzlePersistenceAdapter` |
| `PuzzleAttemptRepository` | `recordFirst(attempt): Boolean` — 이미 기록이 있으면 무시(false) | `persistence/PuzzlePersistenceAdapter` |
| `PuzzleThemeTagger` | `tag(fenBeforeLastMove, lastMove, solution): Set<PuzzleTheme>`, `zugzwangProbes(fen, solution): List<ZugzwangProbe>` | `chess/ChesslibPuzzleThemeTagger` |
| `ChessEngine` | `evaluate(fen, depth): PositionEval`, `evaluateAmong(fen, depth, moves): PositionEval`(UCI `searchmoves`) (`suspend`) | `engine/StockfishEngineAdapter` |
| `PositionEvalCache` | `get(key: PositionEvalKey): PositionEval?`, `put(key, eval)` (`suspend`) | `cache/LocalPositionEvalCacheAdapter` (`local`), `cache/RedisPositionEvalCacheAdapter` (`redis`) |
| `PositionEvalRepository` | `findByKey(key)`, `upsert(key, eval)` (`suspend`) — 로컬 L2 영속 캐시 | `persistence/PositionEvalCachePersistenceAdapter` |
| `OpeningBook` | `lookup(fen): Opening?` — 포지션(FEN 앞 3필드: 배치·차례·캐슬링)에 이름 붙은 오프닝, 없으면 null. `lineOf(name): OpeningLine?` — 이름이 정확히 같은 줄(여럿이면 가장 짧은 수순), 없으면 null | `chess/LichessOpeningBook` |

## 주요 흐름

1. Controller → `port/in` UseCase 호출 → 애플리케이션 서비스가 구현.
2. 서비스 → `port/out` 호출 → 어댑터가 DB/외부 API/엔진/체스 규칙으로 변환.

`ChessGameClient`는 `source` 프로퍼티로 자기 출처를 노출 → `ImportGameService`가 여러 구현 중 알맞은 클라이언트를 선택한다(새 플랫폼은 어댑터만 추가).

## 변경 시 주의사항

- **인터페이스 변경의 파급**: 시그니처를 바꾸면 모든 구현 어댑터 + 호출 서비스가 동시에 영향받는다. 도메인 타입(`Flow<Game>`, `EvalScore` 등)만 노출하고 프레임워크 타입을 끌어들이지 말 것.
- **반환 타입 계약**: `findAnalysis`(nullable)와 `getAnalysis`(예외)처럼 null 정책이 메서드별로 다르다 — 새 메서드 추가 시 명확히.
- 새 외부 연동은 `port/out`에 능력을 먼저 정의하고 어댑터를 구현하는 순서를 지킨다.
