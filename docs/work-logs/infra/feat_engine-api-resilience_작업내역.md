# 엔진·외부 API 복원력 및 캐시 전환 구조 구축 (`feat/engine-api-resilience`)

- **날짜**: 2026-12-12
- **브랜치**: `feat/engine-api-resilience` (from `main`)
- **영역**: `infra` (백엔드 캐시·엔진 보호·외부 API 복원력·모니터링 프로파일 정리)

---

## What & Why

Stockfish 엔진 연산 병목/중복 실행과 Lichess·Chess.com 외부 API 과도한 호출·429 차단 위험을 줄이고, 로컬(단일 서버)과 프로덕션(다중 인스턴스) 환경에 맞게 저장소 백엔드를 전환할 수 있는 구조를 구축했다. 아울러 평소 로컬 개발에 불필요한 모니터링 스택(Loki/Tempo/Prometheus/Grafana)을 프로파일로 분리하고 핵심 지표를 Micrometer로 연결했다.

### 의사결정 요약

| 항목 | 결정 | 이유 |
| --- | --- | --- |
| 캐시·락·Rate Limiter 백엔드 전환 | `chessriend.infra.store=local\|redis` 프로퍼티로 어댑터 전환 | 로컬은 추가 인프라 없이 Caffeine L1 + PostgreSQL L2 + 인메모리 락/리미터로 가볍게 쓰고, 프로덕션은 Reactive Redis + Lua 스크립트로 다중 인스턴스 간 상태 공유 |
| Redis 구현 방식 | `spring-boot-starter-data-redis-reactive` + Lua 스크립트 | Spring Boot 4 + WebFlux Coroutines와 호환성이 높고 블로킹 호출(`.block()`) 없이 원자적 Rate Limit(`INCR`+`PEXPIRE`+`PTTL`)과 토큰 검증 락 해제 구현 가능 |
| 포지션 캐시 키 | FEN 앞 4필드(기물배치·차례·캐슬링·앙파상) + `depth` + `multiPv` | 수 카운터(halfmove/fullmove)를 제거해 트랜스포지션과 반복 오프닝에서 캐시 적중률 극대화 |
| 엔진 취소 복구 | `process.destroy()` 대신 `stop` + `isready`/`readyok` 재사용 (유예 시간 초과 시에만 `destroy`) | 분석 중 뒤로가기/새로고침마다 프로세스 재생성과 128MB 해시 테이블 재할당이 일어나는 오버헤드 제거 |
| 동일 게임 중복 분석 | `RunGameAnalysisService` Single-flight 합치기 | 여러 탭이나 연타로 같은 게임 분석이 중복 실행되는 낭비 방지, 마지막 구독자 이탈 시에만 엔진 작업 취소 |
| 모니터링 스택 | `docker-compose.yml` `profiles: ["monitoring"]`/`["redis"]` + Spring `monitoring` 프로파일 분리 | 평소 `docker compose up -d`로 PostgreSQL만 띄워 가볍게 개발하고, Loki/Tempo 꺼진 상태의 백그라운드 전송 에러 제거 |

---

## 계약 (DB · 예외 · 프로파일)

### DB 마이그레이션 (`V11__create_position_eval_cache.sql`)

| 테이블 | 컬럼 | 제약 / 인덱스 |
| --- | --- | --- |
| `position_eval_cache` | `fen_key VARCHAR(128)`, `depth INT`, `multi_pv INT`, `eval_json JSONB`, `created_at TIMESTAMPTZ`, `last_accessed_at TIMESTAMPTZ` | PK `(fen_key, depth, multi_pv)`, Index `idx_position_eval_cache_last_accessed_at` |

### 예외 매핑 (`shared/exception/Exceptions.kt`)

| 예외 | 상위 예외 | HTTP | 발생 상황 |
| --- | --- | --- | --- |
| `EngineBusyException` | `EngineException` | 503 | 엔진 풀 대기열 상한(`maxWaitingRequests`) 또는 대기 타임아웃(`acquireTimeoutMs`) 초과 |
| `ImportAlreadyInProgressException` | `ConflictException` | 409 | 동일 `(source, username)` 가져오기가 이미 진행 중 |
| `ExternalApiCircuitOpenException` | `ExternalApiException` | 502 | 외부 API 연속 장애로 서킷 브레이커가 `OPEN` 상태 |

### 실행 프로파일

- **기본(로컬)**: `docker compose up -d` → PostgreSQL만 기동, `chessriend.infra.store=local`, Loki/Tempo 전송 비활성화
- **모니터링 포함**: `docker compose --profile monitoring up -d` + `--spring.profiles.active=monitoring`
- **Redis 모드**: `docker compose --profile redis up -d` + `--spring.profiles.active=redis` (또는 `CHESSRIEND_INFRA_STORE=redis`)

---

## 주요 변경 파일

- **의존성·마이그레이션·설정**
  - `build.gradle.kts` (`caffeine`, `spring-boot-starter-data-redis-reactive`)
  - `src/main/resources/db/migration/V11__create_position_eval_cache.sql`
  - `docker-compose.yml`, `src/main/resources/application.yml`, `src/main/resources/logback-spring.xml`, `monitoring/grafana/provisioning/datasources/datasource.yml`
- **공통 복원력 (`shared/resilience/`, `shared/exception/`)**
  - `InfraStoreProperties.kt`, `ResilienceConfig.kt`, `RateLimiter.kt`, `LocalRateLimiter.kt`, `RedisRateLimiter.kt`, `DistributedLock.kt`, `LocalDistributedLock.kt`, `RedisDistributedLock.kt`, `CircuitBreaker.kt`, `Exceptions.kt`
- **포지션 캐시 (`game/`)**
  - `domain/analysis/PositionEvalKey.kt`
  - `port/out/PositionEvalCache.kt`, `port/out/PositionEvalRepository.kt`
  - `adapter/out/persistence/PositionEvalCachePersistenceAdapter.kt`
  - `adapter/out/cache/LocalPositionEvalCacheAdapter.kt`, `adapter/out/cache/RedisPositionEvalCacheAdapter.kt`
- **엔진 보호 및 분석 (`game/adapter/out/engine/`, `game/application/`)**
  - `ChessEngineProperties.kt`, `EngineProcess.kt`, `UciStockfishProcess.kt`, `StockfishEnginePool.kt`, `StockfishEngineAdapter.kt`, `RunGameAnalysisService.kt`
- **외부 API 안정성 (`game/adapter/out/client/`, `game/application/`)**
  - `ExternalApiResilienceProperties.kt`, `ExternalApiClientSupport.kt`, `LichessClient.kt`, `ChessComClient.kt`, `ImportGameService.kt`
- **테스트**
  - 신규: `PositionEvalKeyTest`, `ResilienceUnitTest`, `RedisResilienceTest`, `PositionEvalCacheAdapterTest`, `StockfishEngineProtectionTest`, `ExternalApiClientSupportTest`, `PositionEvalCachePersistenceAdapterTest`
  - 보강: `RunGameAnalysisServiceTest`, `ImportGameServiceTest`, `LichessClientTest`, `ChessComClientTest`, `GlobalExceptionHandlerTest`, `RealEngineAnalysisTest`

---

## 검증 결과

| 단계 | 돌린 것 | 결과 |
| --- | --- | --- |
| 마이그레이션·jOOQ | `./gradlew flywayMigrate generateJooq` | 통과 (`PositionEvalCache` 테이블 생성 및 코드 생성 확인) |
| 타깃 단위 테스트 | 신규 6개 + 수정 5개 Kotest 스펙 (`PositionEvalKeyTest`, `ResilienceUnitTest`, `RedisResilienceTest`, `PositionEvalCacheAdapterTest`, `StockfishEngineProtectionTest`, `ExternalApiClientSupportTest`, `LichessClientTest`, `ChessComClientTest`, `ImportGameServiceTest`, `RunGameAnalysisServiceTest`, `GlobalExceptionHandlerTest`) | 통과 |
| 통합 테스트 | `ChessriendApplicationTests`, `PositionEvalCachePersistenceAdapterTest`, `GameAnalysisControllerTest`, `GameControllerTest` (PostgreSQL 17 Testcontainers, Redis 미기동 상태) | 통과 |
| 훅 자가 검증 | `.claude/hooks/domain-deps-check.sh`, `kotlin-conventions.sh`, `test-style-guard.sh` (변경 Kotlin 파일 전체) | 위반 0건 |
| Playwright 실서버 | 건너뜀 | 프론트 화면·기존 API 응답 스키마 변경 없는 백엔드/인프라 작업 |

---

## 리뷰 후 버그 수정 (2026-12-12)

코드 리뷰에서 나온 버그 네 가지를 같은 브랜치에서 고쳤다. 구조(Redis 전환·분산 락·Rate Limiter·서킷 브레이커·Single-flight)는 로그인과 기능 확장을 앞두고 그대로 둔다.

| # | 증상 | 원인 | 수정 |
| --- | --- | --- | --- |
| 1 | 분석을 취소해도(SSE 끊김) 엔진이 depth 끝까지 계속 탐색한다. 실제 엔진으로 depth 40 탐색을 300ms에 취소하니 8초 뒤에도 탐색 중이었다 | `UciStockfishProcess.evaluate`의 `job.invokeOnCompletion`은 Job이 **완료된 뒤**에 불린다. 본문이 blocking `readLine`에 막혀 있으면 완료되지 않으므로 `stop`이 가지 않는다. 워치독도 부모와 함께 취소돼 15초 타임아웃마저 사라진다. 수정 전 `destroy()` 핸들러도 같은 이유로 실행된 적이 없다 | 워치독의 `finally`에서 `stop`을 보낸다. 시간 초과(`delay`가 끝남)와 취소(`delay`가 `CancellationException`)를 한 경로로 처리하고, 유예 시간 뒤 `destroy` 예약도 그 자리로 옮겼다 |
| 2 | 시간 초과로 얕게 멈춘 평가가 목표 depth 키로 `position_eval_cache`에 영구 저장된다 | `StockfishEngineAdapter`가 `stop`으로 일찍 끝난 결과와 끝까지 탐색한 결과를 구분하지 못했다 | `EngineProcess.evaluate`가 `EngineSearchResult(eval, completed)`를 돌려준다. `completed=false`면 분석에는 그대로 쓰되 캐시하지 않는다. 도메인 `PositionEval`은 바꾸지 않았다 |
| 3 | 같은 게임 분석의 마지막 구독자가 나가는 순간 새 요청이 들어오면 새 SSE가 끝나지 않는다. 서버 종료로 분석이 취소될 때도 같다 | `unsubscribe`가 락 안에서 취소를 정하고 락을 놓은 뒤에 `job.cancel()`한다. 그 사이 구독이 붙을 수 있고, 취소 경로는 구독자에게 아무것도 보내지 않는다 | 취소 결정과 새 구독 차단(`closed`)을 한 락 안에서 한다. Job이 어떻게 끝나든 `invokeOnCompletion`으로 남은 구독자 채널을 닫는다. 핸들러는 `computeIfAbsent` 안에서 도는 생성자가 아니라 `subscribe()`에서 건다(이미 끝난 Job이면 바로 불리며 맵을 건드리기 때문) |
| 4 | 리체스 429에 0.5초, 1초 뒤 재시도한다 | `Retry-After`가 없으면 지수 백오프로 재시도했다. 리체스 API 문서(lichess-org/api 스펙)는 "429면 대개 1분 기다리면 된다, 요청은 한 번에 하나만"이라고 하고 `Retry-After`는 언급하지 않는다 | `Retry-After`가 있고 상한(`maxRetryAfterSeconds`) 이내일 때만 재시도한다 |

### 재현 테스트 (수정 전 실패 → 수정 후 통과)

| 테스트 | 수정 전 실패 메시지 |
| --- | --- |
| `RealEngineAnalysisTest` "분석을 취소하면 탐색이 곧바로 멈추고 같은 프로세스를 다시 쓴다" | `expected:<true> but was:<false>` (3초 안에 멈추지 않음) |
| `RealEngineAnalysisTest` "시간 초과로 목표 depth 전에 멈춘 평가는 캐시에 저장하지 않는다" | `expected:<[8]> but was:<[40, 8]>` |
| `RunGameAnalysisServiceTest` "진행 중이던 분석이 취소돼도(서버 종료) 그 분석을 기다리던 요청은 멈춰 있지 않고 끝난다" | `Expected value to not be null, but was null` (2초 안에 끝나지 않음) |
| `ExternalApiClientSupportTest` "Retry-After 없는 429는 다시 시도하지 않는다" | `expected:<1> but was:<3>` |

- 더한 테스트: `StockfishEngineProtectionTest` "시간 초과로 depth 전에 멈춘 결과는 돌려주되 캐시에 저장하지 않는다" (엔진 없이 도는 단위 판)
- 3번의 경쟁 조건 자체는 타이밍 창이 좁아 결정적으로 재현하지 못했다. 같은 원인(취소될 때 구독자에게 알리지 않음)을 서버 종료 경로로 재현했다
- 실엔진 테스트 실행: `RUN_ENGINE_TEST=1 CHESS_ENGINE_PATH=/opt/homebrew/bin/stockfish ./gradlew test --tests "org.raonpark.chessriend.game.adapter.out.engine.RealEngineAnalysisTest"`

### 바뀐 파일

- `game/adapter/out/engine/EngineProcess.kt`(`EngineSearchResult`), `UciStockfishProcess.kt`, `StockfishEngineAdapter.kt`
- `game/application/RunGameAnalysisService.kt`
- `game/adapter/out/client/ExternalApiClientSupport.kt`
- 테스트: `RealEngineAnalysisTest`, `StockfishEngineProtectionTest`, `RunGameAnalysisServiceTest`, `ExternalApiClientSupportTest`
- 문서: `game/adapter/README.md`(캐시 저장 조건·429 재시도), `docs/architecture.md`(429 재시도)

### 저장된 데이터

로컬 `position_eval_cache`는 0행이라 얕은 평가가 저장된 적이 없다. 정리할 데이터 없음.

### 검증

| 단계 | 돌린 것 | 결과 |
| --- | --- | --- |
| 재현·관련 테스트 | `RealEngineAnalysisTest`(실엔진), `StockfishEngineProtectionTest`, `RunGameAnalysisServiceTest`, `ExternalApiClientSupportTest`, `LichessClientTest`, `ChessComClientTest` | 34개 통과 |
| 백엔드 전체 | `./gradlew test` | 573개 통과, 4개 건너뜀(실엔진 테스트 — 환경변수 없을 때) |
| 실서버 | 건너뜀 | API 응답 모양·화면 변경 없음. 취소 동작은 실엔진 테스트가 풀·실제 Stockfish로 재현·확인 |
