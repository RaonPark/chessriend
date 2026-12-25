# game.adapter

## 역할

**가장 바깥 계층**. `port`를 구현하거나(`out/`) 호출하는(`in/`) 어댑터들. 외부 기술(HTTP, R2DBC/jOOQ, Stockfish 프로세스, chesslib)과 도메인 모델을 잇는다.

```
adapter/
├── in/web/         # REST Controller (suspend / Flow SSE) + DTO
└── out/
    ├── persistence/  # R2DBC + jOOQ
    ├── cache/        # 포지션 평가 캐시 (Local / Redis)
    ├── client/       # Lichess / Chess.com API (WebClient + 복원력)
    ├── engine/       # Stockfish UCI 프로세스 풀 (Bulkhead + stop 재사용)
    └── chess/        # chesslib (PGN·FEN·희생·퍼즐 테마) + 리체스 오프닝 표
```

## in/web — REST Controller

| 파일 | 내용 |
| --- | --- |
| `GameController.kt` | `/api/games` — 목록·오프닝 집계/머리판·상세·PGN 생성·주석/메모·삭제·import SSE |
| `GameAnalysisController.kt` | `/api/games/{gameId}/analysis` — 조회, `GET /run`(SSE), `GET /run/status`(한도 확인) |
| `ClientNetworks.kt` | 요청 IP → `ClientNetwork` 변환 (IP별 분석 한도용, DNS 조회 없음) |
| `FolderController.kt` | `/api/folders` — CRUD, 게임 넣기/빼기 (폴더 DTO 포함) |
| `PuzzleController.kt` | `/api/puzzles` — `X-Visitor-Id` 기반 종류별 무작위 출제·테마 수·내 실수 수·풀이 결과 기록 |
| `PuzzleResponse.kt` | 퍼즐 요청/응답 DTO 모음 |
| `GameResponse.kt` | 게임·오프닝·분석 요청/응답 DTO 모음 |

- 컨트롤러는 `suspend fun`으로 DTO를 직접 반환한다(스트리밍은 `Flow<ServerSentEvent<Any>>`). **`Mono`/`ResponseEntity`/try-catch 금지** — 예외는 `GlobalExceptionHandler`가 매핑.
- 변환 규약: Domain→DTO는 `companion object { fun from() }`, DTO→Domain은 `fun toDomain()`/`toCommand()`.

## out/persistence — R2DBC + jOOQ

| 파일 | 내용 |
| --- | --- |
| `GameEntity.kt` | `@Table("games")` + `Persistable<Long>` (`moves`/`annotations`는 JSONB) |
| `R2dbcGameRepository.kt` | 단순 CRUD용 `CoroutineCrudRepository` (jOOQ 전환 예정) |
| `GamePersistenceAdapter.kt` | 검색 조건·페이지네이션·오프닝 집계/전적 동적 쿼리 (`bindQuery` 실행) |
| `GameAnalysisPersistenceAdapter.kt` | `game_analyses` UPSERT, 조회/일괄 조회/삭제 |
| `PuzzlePersistenceAdapter.kt` | `puzzles`·`puzzle_generations`·`puzzle_attempts` 저장/조회 |
| `FolderPersistenceAdapter.kt` | `folders`/`game_folders` CRUD와 중복 이름 예외 변환 |
| `PositionEvalCachePersistenceAdapter.kt` | `position_eval_cache` UPSERT·조회(로컬 L2) |

## out/cache — 포지션 평가 캐시

| 파일 | 내용 |
| --- | --- |
| `LocalPositionEvalCacheAdapter.kt` | `store=local`(기본). Caffeine L1 + PostgreSQL L2 2단 캐시와 지표 |
| `RedisPositionEvalCacheAdapter.kt` | `store=redis`. `ReactiveStringRedisTemplate` 공유 캐시(fail-open) |

**jOOQ → R2DBC 패턴**(`GamePersistenceAdapter.bindQuery`):
```kotlin
val sql = query.getSQL(ParamType.NAMED)          // jOOQ가 타입세이프하게 SQL 생성
var spec = databaseClient.sql(sql)
query.params.entries.forEachIndexed { i, (_, p) ->
    spec = when (val v = p.value) {
        null -> spec.bindNull(i, p.type)              // 값 지우기(SET col = NULL)
        is JSONB -> spec.bind(i, Json.of(v.data()))   // JSONB → R2DBC Json
        else -> spec.bind(i, v)
    }
}
```

## out/client — 외부 API (WebClient)

| 파일 | 내용 |
| --- | --- |
| `LichessClient.kt` (+ `LichessConfig`) | `lichess.org` NDJSON 스트림 → `Flow<Game>` (시계로 `timeSpent` 계산) |
| `ChessComClient.kt` (+ `ChessComConfig`) | `api.chess.com` 월별 아카이브 조회 → 날짜 필터 → `Flow<Game>` |
| `ExternalApiClientSupport.kt` | 타임아웃·RateLimiter·재시도·CircuitBreaker·지표를 적용한 WebClient 공통 지원 |

- 코루틴 WebClient 확장(`awaitBody`/`bodyToFlow`)만 사용, **`.block()` 금지**.
- 오류 매핑: `429 → ExternalApiRateLimitException`, `404 → ExternalApiUserNotFoundException`, 서킷 오픈 → `ExternalApiCircuitOpenException`(502), 그 외 → `ExternalApiException`.

## out/engine — Stockfish UCI

```
StockfishEngineAdapter → StockfishEnginePool → UciStockfishProcess × N → UciParser
StockfishCandidateEngineAdapter → UciStockfishProcess × 1 → UciParser   (내 실수 퍼즐, 분석 풀과 따로)
```

| 파일 | 내용 |
| --- | --- |
| `ChessEngineProperties.kt` | `@ConfigurationProperties("chess.engine")` — 경로·탐색·풀·Bulkhead 설정 |
| `StockfishEngineAdapter.kt` | `ChessEngine` 구현 — 캐시 조회 후 평가, `evaluateAmong` 제한 탐색 |
| `StockfishEnginePool.kt` | 지연 초기화 Channel 풀, Bulkhead 대기 제한, 오류·취소 시 프로세스 재사용/교체 |
| `UciStockfishProcess.kt` (+ `EngineProcess.kt`) | 프로세스 1개 래퍼 (`Dispatchers.IO` blocking I/O, `stop`/`isready` 검증) |
| `UciParser.kt` | `info ... score cp|mate` 파싱과 백 관점 부호 보정, MultiPV 후보 수순 묶기 |
| `StockfishCandidateEngineAdapter.kt` | `CandidateEngine` 구현 — 내 실수 퍼즐용 전용 프로세스 1개(`chess.puzzle.mistake`) |

## out/chess — 체스 규칙 (chesslib)

| 파일 | 내용 |
| --- | --- |
| `ChesslibPuzzleThemeTagger.kt` | 리체스 `cook.py` 기반 전술 테마 판정과 추크츠방 후보·널 무브 FEN 제공 |
| `PuzzleLine.kt` | 테마 판정용 수순·보드 복사본과 기하 분석(`Geometry`) |
| `LichessOpeningBook.kt` | `resources/openings/{a..e}.tsv` 지연 로드 및 포지션 키→오프닝 매핑 |
| `ChesslibAdapter.kt` | PGN 파싱, FEN 재구성, 합법 수 SEE 희생 판정, 퍼즐 생성 보조 |

도메인을 chesslib에서 격리하기 위한 유일한 지점 — chesslib 타입은 이 패키지 밖으로 새어나가지 않는다.

## 데이터 접근 요약

- jOOQ 사용: `GamePersistenceAdapter`, `GameAnalysisPersistenceAdapter`, `FolderPersistenceAdapter`, `PuzzlePersistenceAdapter`, `PositionEvalCachePersistenceAdapter`.
- R2DBC 사용: `R2dbcGameRepository`(CRUD), `DatabaseClient`(jOOQ 실행). 전부 논블로킹.
- `Dispatchers.IO`는 **엔진 프로세스 I/O에서만** 사용한다.

## 변경 시 주의사항

- **인라인 파라미터**: `bindQuery`는 SQL에 직접 박힌 인라인 값을 바인딩하지 않는다(자리 수 불일치 `IndexOutOfBoundsException`).
- **JSONB 바인딩**: jOOQ `JSONB`는 반드시 `Json.of(...)`로 변환한다.
- **rating은 boxed `Int?`로 조회**: `row.get("white_rating", Int::class.javaObjectType)` (primitive는 NULL 시 NPE).
- **jOOQ 참조 최신화**: 스키마 변경 후 `flywayMigrate` → `generateJooq` 순서로 재생성한다.
- **퍼즐 재생성 ID 유지**: `PuzzlePersistenceAdapter`는 `ON CONFLICT (game_id, mode, move_index) DO UPDATE`로 같은 종류·같은 수의 퍼즐 ID를 유지해 풀이 기록을 보존한다. 지우기·생성 표시도 종류별이라 한 종류를 다시 만들어도 다른 종류는 그대로다.
- **타임아웃 결과 미캐싱**: `StockfishEngineAdapter`는 목표 depth까지 끝난 결과만 캐시에 저장한다.
- **외부 API 429 재시도**: `ExternalApiClientSupport`는 `Retry-After`가 있고 상한 이내일 때만 재시도하며, 404는 서킷 장애로 집계하지 않는다.
- **목록 조회 비용**: `findAll`은 `SELECT *`라 JSONB `moves`/`annotations`까지 읽는다(최적화 여지).
- **컨트롤러/엔진 풀**: 컨트롤러는 `Mono`/`ResponseEntity`/try-catch 금지, 엔진 풀은 borrow/반납 경로를 깨지 않는다.
