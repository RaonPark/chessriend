# game.adapter

## 역할

**가장 바깥 계층**. `port`를 구현하거나(`out/`) 호출하는(`in/`) 어댑터들. 외부 기술(HTTP, R2DBC/jOOQ, Stockfish 프로세스, chesslib)과 도메인을 잇고, 외부 모델 ↔ 도메인 모델 변환을 책임진다.

```
adapter/
├── in/web/         # REST Controller (suspend / Flow SSE) + DTO
└── out/
    ├── persistence/  # R2DBC + jOOQ
    ├── cache/        # 포지션 평가 캐시 (로컬: Caffeine+Postgres / 프로덕션: Reactive Redis)
    ├── client/       # Lichess / Chess.com API (WebClient + Rate Limit/Retry/CircuitBreaker)
    ├── engine/       # Stockfish UCI 프로세스 풀 (Bulkhead + stop 재사용)
    └── chess/        # chesslib (PGN 파싱·FEN 재구성·희생 판정·퍼즐 테마) + 리체스 오프닝 표
```

## in/web — REST Controller

| 파일 | 내용 |
| --- | --- |
| `GameController.kt` | `/api/games` — 목록(검색 조건: 결과·상대 레이팅·오프닝·폴더 등, 분석 요약·폴더 태그 포함)/상세/PGN생성/주석/애칭·메모(`PUT /{id}/note`)/삭제 + `GET /openings`(오프닝 패밀리 → 변화 게임 수. 목록 쿼리 `openingFamily`·`openingVariation`·`openingBase`, 패밀리 없는 변화·기본형이나 둘을 함께 보내면 400) + `GET /openings/summary`(오프닝 머리판, 같은 오프닝 쿼리) + 목록 쿼리 `timeCategory` 여러 개·`analyzed` + `GET /import`(SSE, `text/event-stream`) |
| `GameAnalysisController.kt` | `/api/games/{gameId}/analysis` — 저장/조회 + `GET /run`(SSE: `progress`/`complete`) |
| `FolderController.kt` | `/api/folders` — 목록(게임 수)/생성(201)/이름 변경/삭제(204) + `/{id}/games` 넣기·빼기. DTO(`CreateFolderRequest`, `FolderResponse` 등) 포함 |
| `PuzzleController.kt` | `/api/puzzles` — 방문자는 `X-Visitor-Id` 헤더(UUID, 형식이 틀리면 400). `GET /random?exclude=&theme=&includeSolved=`(무작위 퍼즐 + 테마 기준 전체/안 푼 수. 헤더가 있고 `includeSolved=false`면 푼 퍼즐 제외, 없으면 `puzzle: null` 200, 알 수 없는 테마 400) + `GET /themes`(전체/안 푼 수 + 모든 테마별 수) + `POST /{id}/attempts`(결과 기록 204, 헤더 필수, 모르는 outcome 400, 없는 퍼즐 404) |
| `PuzzleResponse.kt` | `RandomPuzzleResponse(puzzle, totalCount, remainingCount)`, `PuzzleResponse`(테마는 선언 순서 이름 배열, `moveNumber`, `history` = 퍼즐 순간까지 게임 수순 SAN), `PuzzleGameResponse`, `PuzzleThemeCountsResponse`(테마별 `count`·`remaining`), `PuzzleAttemptRequest(outcome, hintUsed)` |
| `GameResponse.kt` | 게임 요청/응답 DTO 모음 (`GameResponse`, `GameDetailResponse`, `PagedGameResponse`, `AnnotationRequest`, `BoardArrowDto`, `AnalysisSummaryResponse`, `GameNoteRequest/Response`, `OpeningFamilyResponse`·`OpeningVariationResponse`, `OpeningSummaryResponse`, `GameResponse.finalFen`, `GameAnalysis*`, `CreateGameFromPgnRequest` 등) |

- 컨트롤러는 `suspend fun`으로 DTO를 직접 반환(또는 스트리밍은 `Flow<ServerSentEvent<Any>>`). **`Mono`/`ResponseEntity`/try-catch 금지** — 예외는 `shared`의 `GlobalExceptionHandler`가 매핑.
- 변환 규약: Domain→DTO는 `companion object { fun from() }`, DTO→Domain은 `fun toDomain()`/`toCommand()`.

## out/persistence — R2DBC + jOOQ

| 파일 | 내용 |
| --- | --- |
| `GameEntity.kt` | `@Table("games")` + `Persistable<Long>`. `moves`/`annotations`는 JSONB(`io.r2dbc.postgresql.codec.Json`), `nickname`/`memo`. `isNewEntity`로 INSERT/UPDATE 구분 |
| `R2dbcGameRepository.kt` | `CoroutineCrudRepository` + 커스텀(`existsBySourceGameId`, `deleteAllByIdIn`) — 단순 CRUD |
| `GamePersistenceAdapter.kt` | 복잡 쿼리: `GameSearchCriteria` → jOOQ 조건(소유자 쪽 판별, 상대 레이팅 `CASE`, 폴더 서브쿼리, 오프닝 필터 = 이름 일치 또는 `"패밀리:"`·`"패밀리: 변화,"` 접두 `LIKE` — `%`·`_`·`\`는 백슬래시로 이스케이프), 시간 분류 `IN`, 분석한 게임만 `EXISTS(game_analyses)`, 페이지네이션(`played_at`·`id` 내림차순), 오프닝 이름별 집계, 오프닝 전적 `countOutcomes`(한 번의 집계),  `updateOpening` → `DatabaseClient`로 실행(`bindQuery`). Domain↔Entity·JSONB 직렬화(Jackson) |
| `GameAnalysisPersistenceAdapter.kt` | `game_analyses` UPSERT(`onConflict(GAME_ID).doUpdate()`), 조회/일괄 조회(`IN`)/존재/삭제 |
| `PuzzlePersistenceAdapter.kt` | `puzzles` + `puzzle_generations`(게임별 생성 완료 표시 — 0개여도 남겨 백필 재처리 방지). 정답은 공백 구분 UCI, 테마는 `VARCHAR[]` — 필터 `:theme = ANY(themes)`, 테마별 수 `unnest` 집계, 모르는 테마 이름은 무시. 게임 삭제 시 FK CASCADE. 재생성은 `ON CONFLICT (game_id, move_index) DO UPDATE` — 같은 수의 퍼즐은 ID가 유지돼 풀이 기록이 남고, 사라진 수의 퍼즐만 삭제. `puzzle_attempts`(방문자·퍼즐 PK)도 담당: 기록은 `INSERT ... SELECT FROM puzzles ... ON CONFLICT DO NOTHING`(첫 결과만), 안 푼 퍼즐은 `NOT EXISTS`, 안 푼 수는 `count(*) FILTER (WHERE NOT EXISTS ...)` |
| `FolderPersistenceAdapter.kt` | `folders`/`game_folders`. 게임 넣기는 `INSERT ... SELECT ... ON CONFLICT DO NOTHING`(없는·중복 게임 무시), 유니크 위반 → `DuplicateFolderNameException` |
| `PositionEvalCachePersistenceAdapter.kt` | `position_eval_cache`(복합 PK `fen_key, depth, multi_pv`). `ON CONFLICT DO UPDATE`로 포지션 평가 영속 캐시 저장·조회(로컬 L2) |

## out/cache — 포지션 평가 캐시

| 파일 | 내용 |
| --- | --- |
| `LocalPositionEvalCacheAdapter.kt` | `chessriend.infra.store=local`(기본). Caffeine L1 + PostgreSQL(`PositionEvalRepository`) L2 2단 캐시 + Micrometer `chessriend.cache.eval`·`CaffeineCacheMetrics` |
| `RedisPositionEvalCacheAdapter.kt` | `chessriend.infra.store=redis`. `ReactiveStringRedisTemplate` 기반 공유 캐시(설정 TTL, 장애 시 fail-open) |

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
| `LichessClient.kt` (+ `LichessConfig`) | `lichess.org` NDJSON 스트림 → `Flow<Game>`. 토큰 있으면 `Authorization: Bearer`. 시계 배열로 `timeSpent` 계산. `ExternalApiClientSupport` 경유 |
| `ChessComClient.kt` (+ `ChessComConfig`) | `api.chess.com` 월별 아카이브 조회 → 날짜 필터 → 최신순 정렬 → `Flow<Game>`. User-Agent `Chessriend/1.0`, maxInMemorySize 16MB. `ExternalApiClientSupport` 경유 |
| `ExternalApiClientSupport.kt` (+ `ExternalApiResilienceProperties`) | Netty 타임아웃 적용 WebClient 생성 + Outbound `RateLimiter` 스로틀링 + 429 재시도(`Retry-After`가 있을 때만)·5xx 백오프 재시도 + 소스별 `CircuitBreaker` + Micrometer 요청/서킷 지표 |

- 코루틴 WebClient 확장(`awaitBody`/`bodyToFlow`)만 사용, **`.block()` 금지**.
- API 오류 → `shared`의 외부 API 예외로 변환: `429 → ExternalApiRateLimitException`, `404 → ExternalApiUserNotFoundException`, 서킷 오픈 → `ExternalApiCircuitOpenException`(502), 그 외 → `ExternalApiException`.

## out/engine — Stockfish UCI

```
StockfishEngineAdapter → StockfishEnginePool → UciStockfishProcess × N → UciParser
```

| 파일 | 내용 |
| --- | --- |
| `ChessEngineProperties.kt` | `@ConfigurationProperties("chess.engine")` — path/depth/threads/hashMb/poolSize/timeout + Bulkhead(`maxWaitingRequests`, `acquireTimeoutMs`, `stopGraceTimeoutMs`) |
| `StockfishEngineAdapter.kt` | `ChessEngine` 구현 — `evaluate`는 `PositionEvalCache` 먼저 조회 후 미스 시 풀에서 평가하고, 목표 depth까지 끝까지 탐색한 결과만 캐시에 저장(시간 초과로 `stop`된 결과는 저장하지 않음). `evaluateAmong`은 `go depth N searchmoves …`로 정해 준 수 안에서만 탐색(빈 목록은 거부) |
| `StockfishEnginePool.kt` | Channel 기반 프로세스 풀. **지연 초기화**, **Bulkhead**(대기열 상한·타임아웃 초과 시 `EngineBusyException` 503), 오류·취소 시 `ensureReady` 점검 후 살아 있으면 재사용·응답 없을 때만 교체, `DisposableBean`로 종료 정리 |
| `UciStockfishProcess.kt` (+ `EngineProcess.kt`) | 프로세스 1개 래퍼. `Dispatchers.IO`에서 blocking UCI I/O, 타임아웃·취소 시 `stop` 전송(유예 시간 초과 시에만 `destroy`) 및 `isready`/`readyok` 검증 |
| `UciParser.kt` | `info ... score cp|mate` 파싱 + side-to-move → 백 관점 부호 보정(`flipFor`) |

## out/chess — 체스 규칙 (chesslib)

| 파일 | 내용 |
| --- | --- |
| `ChesslibPuzzleThemeTagger.kt` | `PuzzleThemeTagger` 구현. 리체스 lichess-puzzler `cook.py` 규칙을 옮김(포크·스큐어·X-ray·디플렉션·정리 희생·간섭·사잇수·유인·트래핑·조용한 수 등) + 직접 정의한 상대 핀. 추크츠방 후보(상대 체크 아님·합법 수 ≤ 15)와 널 무브 FEN 제공 |
| `PuzzleLine.kt` | 테마 판정용 라인(상대 실수 + 정답 수순의 수·보드 복사본) + `Geometry`(공격자·방어·X-ray 수비·나쁜 자리·절대 핀 줄·갇힘·물질 차) |
| `LichessOpeningBook.kt` | `OpeningBook` 구현. `resources/openings/{a..e}.tsv`(리체스 chess-openings, CC0 — 같은 폴더 README)의 각 줄 수순을 chesslib로 재생해 마지막 포지션 키(FEN 앞 3필드) → 이름 맵. 첫 조회 때 한 번 읽음(`lazy`), 같은 포지션이 두 번 나오면 먼저 나온 줄. `lineOf(name)`은 이름이 같은 줄 중 수순이 가장 짧은 것 |
| `ChesslibAdapter.kt` | `ChessRules` 구현. `parsePgn`(메인라인 + 1단계 변형선 추출), `reconstructFens`(SAN→FEN, 부분 재생 허용), `analyzeMove`(**합법 수만으로** 목적지 정적 교환 평가(SEE) → `MoveClassifier.isSacrifice`로 `isAtRisk` 판정: 순손실 ≥ 2, 또는 그 기물을 더 싼 기물이 먼저 잡으며 순손실 ≥ 1(폰 제외). 킹에 핀된 기물은 공격자에서 제외). 퍼즐 생성용 `materialDiff`(폰 1·나이트 3·비숍 3·룩 5·퀸 9), `hasMaximumCastlingRights`(킹·룩이 제자리인 만큼 권한이 남았는지 — 리체스 `maximum_castling_rights`), `nonMatingMoves`(메이트가 아닌 합법 수 UCI) |

도메인을 chesslib에서 격리하기 위한 유일한 지점 — chesslib 타입은 이 패키지 밖으로 새어나가지 않는다.

## 데이터 접근 요약

- jOOQ 사용: `GamePersistenceAdapter`, `GameAnalysisPersistenceAdapter`, `FolderPersistenceAdapter`, `PuzzlePersistenceAdapter` (동적 WHERE·페이지네이션·집계·UPSERT).
- R2DBC 사용: `R2dbcGameRepository`(CRUD), `DatabaseClient`(jOOQ 실행). 전부 논블로킹.
- `bindQuery`(jOOQ → `DatabaseClient`)는 **인라인 파라미터를 바인딩하지 않는다** — `selectOne()`의 `1`처럼 SQL에 직접 들어간 값까지 바인딩하면 자리 수가 어긋난다(`IndexOutOfBoundsException`).
- `Dispatchers.IO`는 **엔진 프로세스 I/O에서만** 사용(DB 접근엔 사용하지 않음).

## 변경 시 주의사항

- **JSONB 바인딩**: jOOQ `JSONB`는 R2DBC Postgres 코덱이 직접 인코딩하지 못한다 → 반드시 `Json.of(...)`로 변환(`bindQuery` 참고).
- **rating은 boxed `Int?`로 조회**: `row.get("white_rating", Int::class.javaObjectType)`. primitive로 받으면 NULL 레이팅(익명·FEN 게임)에서 NPE.
- **jOOQ 참조 최신화**: 스키마 변경 후 `flywayMigrate` → `generateJooq`를 돌려야 `GAMES`/`GAME_ANALYSES` 참조가 맞다.
- **목록 조회 비용**: `findAll`은 `SELECT *`라 JSONB `moves`/`annotations`까지 읽는다. 목록에 실제로 불필요하면 필요한 컬럼만 선택하도록 최적화 여지가 있다.
- **컨트롤러 규칙**: `Mono`/`ResponseEntity`/try-catch 금지, SSE는 `produces = TEXT_EVENT_STREAM_VALUE`.
- **엔진 풀**: poolSize/timeout은 `chess.engine.*`로 조절. 프로세스 누수 방지를 위해 borrow/반납 경로를 깨지 말 것.
