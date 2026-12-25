# game.port

## 역할

도메인/애플리케이션과 외부 세계 사이의 **경계 인터페이스(Ports)**. 구현은 `adapter`, 사용은 `application`에 있다. 프레임워크에 의존하지 않는다.

- **`in/`** — Inbound Port: 애플리케이션 UseCase 계약 (Controller가 호출).
- **`out/`** — Outbound Port: 외부 능력 인터페이스 (Adapter가 구현).

## port/in (UseCase 인터페이스)

| 인터페이스 | 대표 메서드 | 역할 |
| --- | --- | --- |
| `ImportGameUseCase` | `importGames`, `getImportStatus` | 외부 API 게임 스트리밍 저장 / 마지막 게임 시각·쿨다운 조회 |
| `CreateGameFromPgnUseCase` | `createFromPgn` | PGN 붙여넣기로 단일 게임 생성 |
| `GetGameUseCase` | `getGame`, `getGames`, `finalFenOf`, `getOpeningGroups`, `delete*`, `update*` | 조회·검색·삭제·마지막 장면·오프닝 집계·주석/메모 갱신 |
| `GetOpeningSummaryUseCase` | `getOpeningSummary` | 오프닝 머리판(수순·전적·cp loss 평균) 조회 |
| `GetGameAnalysisUseCase` | `getAnalysis`, `findAnalysis`, `findSummaries` | 분석 단건 조회(strict/nullable) 및 목록 요약 일괄 조회 |
| `ManageFolderUseCase` | `getFolders`, `createFolder`, `renameFolder`, `deleteFolder`, `addGames`/`removeGames` | 폴더 CRUD와 게임별 폴더 조회 |
| `RunGameAnalysisUseCase` | `runAnalysis` | 백엔드 Stockfish 분석 실행(진행률 SSE 스트림) |
| `GeneratePuzzlesUseCase` | `generateForGame` | 분석된 게임의 전술 퍼즐 재생성 |
| `GenerateMistakePuzzlesUseCase` | `generateForGame` | 분석된 게임의 내 실수 퍼즐 재생성 |
| `SchedulePuzzleGenerationUseCase` | `schedule` | 퍼즐 생성을 백그라운드 큐에 예약(즉시 반환) |
| `GetPuzzleUseCase` | `getRandom`, `count`, `countByTheme`, `countMistakes` | 무작위 퍼즐 출제 및 테마별·내 실수 분류별·단계별 전체/안 푼 수 조회 |
| `RecordPuzzleAttemptUseCase` | `record` | 방문자·퍼즐당 첫 풀이 결과만 기록 |
| `SaveGameAnalysisUseCase` | `saveAnalysis` | 분석 결과 저장 |

> 가져오기 조건은 `GameFetchCriteria`, 목록 검색 조건은 도메인 `GameSearchCriteria`를 사용한다.

## port/out (외부 의존 인터페이스)

| 인터페이스 | 대표 메서드 | 구현 어댑터 |
| --- | --- | --- |
| `GameRepository` | `save`, `findById`, `findAll`, `count*`, `findLatestPlayedAt`, `update*`, `delete*` | `persistence/GamePersistenceAdapter` |
| `GameAnalysisRepository` | `save`, `findByGameId`, `findByGameIds`, `existsByGameId`, `deleteByGameId` | `persistence/GameAnalysisPersistenceAdapter` |
| `FolderRepository` | `insert`, `findById`, `existsByName`, `findAllWithCounts`, `rename`, `delete`, `addGames`/`removeGames` | `persistence/FolderPersistenceAdapter` |
| `ChessGameClient` | `fetchGames`, `source` | `client/LichessClient`, `client/ChessComClient` |
| `ChessRules` | `parsePgn`, `reconstructFens`, `analyzeMove`, `applyUci`, `isGameOver`, `materialDiff` 등 | `chess/ChesslibAdapter` |
| `PuzzleRepository` | `replaceForGame`, `findRandom`, `existsById`, `count`, `countByTheme`, `countMistakes`, `findGameIdsPendingGeneration` | `persistence/PuzzlePersistenceAdapter` |
| `PuzzleAttemptRepository` | `recordFirst` | `persistence/PuzzlePersistenceAdapter` |
| `PuzzleThemeTagger` | `tag`, `zugzwangProbes` | `chess/ChesslibPuzzleThemeTagger` |
| `ChessEngine` | `evaluate`, `evaluateAmong` | `engine/StockfishEngineAdapter` |
| `CandidateEngine` | `analyze` | `engine/StockfishCandidateEngineAdapter` |
| `PositionEvalCache` | `get`, `put` | `cache/LocalPositionEvalCacheAdapter`, `cache/RedisPositionEvalCacheAdapter` |
| `PositionEvalRepository` | `findByKey`, `upsert` | `persistence/PositionEvalCachePersistenceAdapter` |
| `OpeningBook` | `lookup`, `lineOf` | `chess/LichessOpeningBook` |

## 주요 흐름

1. Controller → `port/in` UseCase 호출 → 애플리케이션 서비스가 구현.
2. 서비스 → `port/out` 호출 → 어댑터가 DB/외부 API/엔진/체스 규칙으로 변환.

`ChessGameClient`는 `source` 프로퍼티로 출처를 노출해 `ImportGameService`가 알맞은 구현을 고른다(새 플랫폼은 어댑터만 추가).

## 변경 시 주의사항

- **인터페이스 변경의 파급**: 시그니처를 바꾸면 모든 구현 어댑터와 호출 서비스가 함께 영향받는다. 프레임워크 타입을 노출하지 않는다.
- **반환 타입 계약**: `findAnalysis`(없으면 `null`)와 `getAnalysis`(없으면 예외)처럼 null 정책이 메서드별로 다르다. `PuzzleAttemptRepository.recordFirst`도 첫 기록만 남기고 중복은 `false`를 반환한다.
- 새 외부 연동은 `port/out`에 인터페이스를 먼저 정의하고 어댑터를 구현한다.
