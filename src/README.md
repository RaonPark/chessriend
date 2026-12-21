# Chessriend — 기술 문서

백엔드 개발에 필요한 내용(스택, 구조, 실행·테스트, 설정, API)과 이 저장소의 개발 방식을 다룬다. 앱 소개는 [루트 README](../README.md), 화면별 사용법은 [사용 가이드](../docs/guide.md)에 있다.

---

## 기술 스택

| 영역 | 스택 |
|------|------|
| Backend | Kotlin 2.3.20, Spring Boot 4.0.5 (Java 25), WebFlux + Coroutines |
| Database | PostgreSQL 17, R2DBC(논블로킹) + jOOQ(타입세이프 SQL) + Flyway(마이그레이션) |
| Cache / Resilience | Caffeine(L1) + PostgreSQL(L2) / Reactive Redis(`chessriend.infra.store=local\|redis`), Outbound Rate Limiter·Circuit Breaker·Engine Bulkhead |
| Frontend | React 19, TypeScript 6, Vite 8, Tailwind CSS v4, 글꼴 Pretendard |
| Chess | chesslib(백엔드 PGN 파싱·FEN 재구성·희생 판정), chess.js + react-chessboard(프론트), Stockfish(UCI / WASM) |
| State | React Query(서버 상태), Zustand(보드 상태, 설정 — 설정은 localStorage 저장) |
| Observability | Micrometer + Prometheus(메트릭), Loki(로그), Tempo(트레이스, OTLP), Grafana |
| Build | Gradle 9.4.1 (Kotlin DSL), pnpm 10 |
| Test | Kotest + MockK + Testcontainers(백엔드), Vitest + MSW + Testing Library(프론트), Playwright(브라우저 확인) |

---

## 아키텍처 개요

백엔드는 헥사고날 아키텍처(Ports & Adapters)를 따른다. 의존 방향은 늘 바깥에서 안쪽이고, `domain`은 외부 라이브러리에 의존하지 않는다.

```
Adapter  →  Port  →  Application  →  Domain
(바깥쪽)                              (안쪽)
```

바운디드 컨텍스트는 `game`(게임·분석·폴더·퍼즐)과 `patchnote`(앱 안 패치 노트) 두 개이고, 공통 코드는 `shared`에 있다. 새 기능을 둘 곳은 [`.claude/rules/architecture.md`](../.claude/rules/architecture.md)에 정해 두었다.

```
src/main/kotlin/org/raonpark/chessriend/
├── game/
│   ├── domain/            # 엔티티·값객체(순수 Kotlin), analysis/ 수 분류, puzzle/ 퍼즐 규칙·테마 → README
│   ├── application/       # UseCase 구현(@Service), 퍼즐 생성·오프닝 재판정 워커 → README
│   ├── port/
│   │   ├── in/            # UseCase 인터페이스
│   │   └── out/           # Repository·Client·Engine·Rules·PuzzleThemeTagger·OpeningBook → README
│   └── adapter/
│       ├── in/web/        # REST Controller (suspend / Flow SSE)
│       └── out/
│           ├── persistence/  # R2DBC + jOOQ 영속성 (게임·분석·폴더·퍼즐·포지션 캐시)
│           ├── cache/        # 포지션 평가 캐시 (Local: Caffeine+PostgreSQL / Prod: Reactive Redis)
│           ├── client/       # Lichess / Chess.com API 클라이언트 (Rate Limit·Retry·CircuitBreaker)
│           ├── engine/       # Stockfish UCI 프로세스 풀 (Bulkhead·stop 재사용)
│           └── chess/        # chesslib 어댑터(PGN 파싱·FEN 재구성·퍼즐 테마 판정)·리체스 오프닝 표 → README (adapter/)
├── patchnote/             # 앱 안 패치 노트 — DB 없이 docs/patch-notes 마크다운을 읽는다 → README
│   ├── domain/            # PatchNote, PatchVersion(버전 비교·종류 MAJOR/MINOR/PATCH)
│   ├── application/       # PatchNoteService (목록·버전별 조회)
│   ├── port/              # in: GetPatchNotesUseCase / out: PatchNoteSource
│   └── adapter/
│       ├── in/web/        # PatchNoteController
│       └── out/markdown/  # classpath 마크다운 읽기 + front matter 파싱
└── shared/                # config, exception, id(Snowflake), domain(PagedResult), resilience(RateLimiter·DistributedLock·CircuitBreaker) → README
```

설계 배경은 [`docs/architecture.md`](../docs/architecture.md) 참고.

### 패키지별 README

| 패키지 | 내용 |
|--------|------|
| [`game/domain`](main/kotlin/org/raonpark/chessriend/game/domain/README.md) | 엔티티·값객체(게임·폴더·검색 조건·애칭/메모), 수 분류(`GameAnalyzer`, `MoveClassifier`), 퍼즐 규칙·테마 |
| [`game/application`](main/kotlin/org/raonpark/chessriend/game/application/README.md) | UseCase 구현, 분석 오케스트레이션, 퍼즐 생성 워커, 트랜잭션·코루틴 흐름 |
| [`game/port`](main/kotlin/org/raonpark/chessriend/game/port/README.md) | in/out 포트 인터페이스 목록과 계약 |
| [`game/adapter`](main/kotlin/org/raonpark/chessriend/game/adapter/README.md) | Controller, 영속성, 외부 API, 엔진, 체스 규칙 어댑터 |
| [`patchnote`](main/kotlin/org/raonpark/chessriend/patchnote/README.md) | 패치 노트 글 형식(front matter)·버전 규칙, 마크다운을 리소스로 읽는 흐름 |
| [`shared`](main/kotlin/org/raonpark/chessriend/shared/README.md) | 전역 예외 처리, Snowflake ID, jOOQ DSLContext 설정 |

프론트엔드 구조는 [`frontend/README.md`](../frontend/README.md) 참고.

---

## 데이터 접근 방식

### jOOQ + R2DBC 조합

- 읽기와 쓰기 모두 jOOQ DSL로 SQL을 만들고 R2DBC `DatabaseClient`로 실행한다.
  - 이유: 스키마 변경을 컴파일 타임에 잡기 위함. raw SQL은 런타임에야 터진다. 쓰기 대부분이 UPSERT·`INSERT … SELECT`·컬럼 일부 수정이라 Spring Data로는 `@Query` 문자열 없이 표현할 수 없다.
- 예외: `games`의 단건 저장·조회·삭제는 아직 Spring Data `CoroutineCrudRepository`(`R2dbcGameRepository`)를 쓴다. jOOQ로 전환 예정(2026-12-09 결정).

```kotlin
// jOOQ DSL → SQL 문자열 → R2DBC 실행 (각 PersistenceAdapter의 bindQuery)
val sql = query.getSQL(ParamType.NAMED)
databaseClient.sql(sql).bind(index, value)...
// - JSONB 파라미터: jOOQ JSONB → io.r2dbc.postgresql.codec.Json 으로 변환 후 바인딩
// - null 파라미터(값 지우기 등): bindNull(index, type)
```

- 목록 검색 조건: `GameSearchCriteria`(플랫폼·시간·결과·상대 레이팅·오프닝·폴더)를 jOOQ `Condition`으로 변환. 소유자 쪽 판별은 `lower(white_name) = lower(owner_username)`.
- JSONB: `games.moves`, `games.annotations`(수별 메모·변형선·화살표), `game_analyses.evaluations`는 JSONB. Jackson으로 직렬화.
- 트랜잭션: 대부분 단일 쿼리/원자적 UPSERT. 여러 쿼리를 묶어야 하는 폴더 생성·이름 변경·삭제(`FolderService`)는 `@Transactional`.
- blocking 없음: 데이터 접근 계층은 전부 논블로킹(R2DBC). `Dispatchers.IO`는 Stockfish 프로세스 I/O에서만 사용.

### DB 마이그레이션 (`main/resources/db/migration`)

| 버전 | 내용 |
|------|------|
| V1 | `games` 테이블 |
| V2 | `owner_username` (게임 소유자) |
| V3 | `annotations` JSONB (수별 메모·변형선) |
| V4 | `game_analyses` 테이블 분리 |
| V5 | `folders`, `game_folders` (게임 ↔ 폴더 다대다) |
| V6 | 시간 정보 없는 PGN 게임 → `OTHER`(기타) 재분류 |
| V7 | 체크메이트로 끝낸 수의 분류 보정 (cpLoss 0 / 분류 없음) |
| V8 | `games.nickname`, `games.memo` (게임 애칭·메모) |
| V9 | `puzzles` (내 게임에서 만든 전술 퍼즐, 게임을 지우면 함께 지워짐) |
| V10 | `puzzle_attempts` (방문자별 퍼즐 결과) |
| V11 | `position_eval_cache` (Stockfish 포지션 FEN 평가 영속 캐시, 로컬 L2) |

이미 병합된 마이그레이션은 수정하지 않는다(훅 `flyway-guard.sh`가 차단). 변경이 필요하면 새 버전을 추가한다.

### jOOQ 코드 생성

생성물은 gitignore되며, 라이브 DB 스키마에서 생성한다. 따라서 DB가 떠 있고 마이그레이션이 적용된 상태여야 한다.

```bash
docker compose up -d postgres   # DB 기동
./gradlew flywayMigrate          # 마이그레이션 적용
./gradlew generateJooq           # build/generated-src/jooq/main 에 생성 (패키지: org.raonpark.chessriend.jooq)
```

스키마 변경(`db/migration/V*.sql` 추가) → `flywayMigrate` → `generateJooq` 순서가 깨지면 `GAMES` 등 참조가 컴파일에 실패한다.

---

## 실행 방법

### 사전 준비

1. Docker — PostgreSQL(+ 선택적으로 모니터링 스택)
2. Stockfish — 백엔드 일괄 분석용 바이너리. macOS: `brew install stockfish` (기본 경로 `/opt/homebrew/bin/stockfish`). 다른 경로면 `CHESS_ENGINE_PATH` 지정.
3. JDK 25, pnpm 10

### 1) 인프라 기동

```bash
docker compose up -d postgres                 # DB만
# 또는 모니터링 포함 전체:
docker compose up -d
```

### 2) 백엔드

```bash
./gradlew flywayMigrate && ./gradlew generateJooq   # 최초 1회(또는 스키마 변경 시)
./gradlew bootRun                                    # http://localhost:8081
```

> 마이그레이션이 추가된 브랜치를 받은 뒤에는 백엔드를 재시작해야 새 컬럼·분류값을 읽을 수 있다.

### 3) 프론트엔드

```bash
cd frontend
pnpm install
pnpm dev          # http://localhost:5173 — /api 요청은 8081로 프록시
```

---

## 빌드 방법

```bash
# 백엔드 (실행 가능 jar)
./gradlew build

# 프론트엔드 (tsc 타입체크 + Vite 번들 → frontend/dist)
cd frontend && pnpm build
```

---

## 테스트 방법

```bash
# 백엔드 — Kotest + MockK, persistence/API 통합/엔진 테스트는 Testcontainers(Docker 필요)
./gradlew test
./gradlew jacocoTestReport     # build/reports/jacoco/test/html
./gradlew test --tests "org.raonpark.chessriend.game.application.FolderServiceTest"   # 한 클래스만. Kotest는 와일드카드를 무시하므로 전체 이름을 쓴다

# 프론트엔드 — Vitest + MSW(API 모킹) + Testing Library
cd frontend
pnpm test            # watch
pnpm test:run        # 1회 실행
pnpm test:coverage
pnpm lint
```

CI(`.github/workflows/ci.yml`)는 push/PR(`main`) 시 백엔드(JDK 25, Flyway→jOOQ→test→JaCoCo)와 프론트(Node 22, test→coverage→build)를 각각 실행하고 PR에 커버리지 코멘트를 단다.

실제 Stockfish로 도는 `RealEngineAnalysisTest`는 `RUN_ENGINE_TEST`와 `CHESS_ENGINE_PATH` 환경 변수가 있을 때만 돈다.

브라우저 시나리오 확인은 Playwright MCP로 한다([`.claude/rules/playwright.md`](../.claude/rules/playwright.md), [`docs/playwright-scenarios.md`](../docs/playwright-scenarios.md)).

---

## 환경 설정

루트 `.env`(예시: `.env.example`)와 `application.yml`을 사용한다(`spring-dotenv`로 `.env` 로드).

| 변수 | 기본값 | 용도 |
|------|--------|------|
| `LICHESS_API_TOKEN` | (없음) | Lichess API 토큰. 없으면 미인증(분당 20회 제한) |
| `CHESS_ENGINE_PATH` | `/opt/homebrew/bin/stockfish` | 백엔드 Stockfish 바이너리 경로 |
| `CHESS_ENGINE_DEPTH` | `18` | 분석 깊이 (프론트 `constants.ts`의 `ANALYSIS_DEPTH`와 동기 유지) |
| `CHESS_ENGINE_MULTI_PV` | `2` | 한 번에 계산하는 후보 수. 유일수 판정과 퍼즐 생성에 2개를 쓴다 |
| `CHESS_ENGINE_POOL_SIZE` | `2` | 동시 분석 프로세스 수 |
| `CHESS_ENGINE_THREADS` / `CHESS_ENGINE_HASH_MB` / `CHESS_ENGINE_TIMEOUT_MS` | `1` / `128` / `15000` | 프로세스당 스레드·해시·포지션 타임아웃 |
| `POSTGRES_*` | `chessriend` / `localhost:5432` | DB 접속(docker-compose 기본값과 동일) |

> `.env`에는 시크릿이 들어갈 수 있으므로 커밋 금지(`.gitignore` 등록됨). 훅 `bash-guard.sh`가 `.env` 읽기를 차단한다.

### 포트 / 서비스 요약

| 서비스 | 포트 | 비고 |
|--------|------|------|
| Backend (Spring) | 8081 | `application.yml: server.port` |
| Frontend (Vite) | 5173 | `/api` → 8081 프록시 |
| PostgreSQL | 5432 | db/user/pass 모두 `chessriend` |
| Grafana | 3000 | admin / admin |
| Prometheus | 9090 | |
| Loki | 3100 | 로그 (logback `Loki4jAppender`, `test` 프로파일 제외) |
| Tempo | 3200 / 4317 / 4318 | 트레이스(OTLP gRPC/HTTP) |

---

## REST API 요약

### 게임

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/games` | 게임 목록. 쿼리: `page`, `size`, `source`, `timeCategory`(여러 개 — `?timeCategory=BULLET&timeCategory=ULTRABULLET`), `analyzed`(`true`면 분석을 저장한 게임만), `outcome`(WIN/LOSS/DRAW, 소유자 관점), `ratingBand`(상대 레이팅 구간, `UNRATED` 포함), `openingFamily`·`openingVariation`(패밀리 안의 변화, 하위 변화 포함)·`openingBase`(`true`면 변화 이름 없는 게임만 — 변화·기본형은 패밀리와 함께, 둘을 같이 보내면 400), `folderId`. 응답에 분석 요약(`analysisSummary`)·폴더 태그·애칭/메모·마지막 장면 `finalFen`(읽을 때 수순을 재생해 계산, 수가 없으면 시작 장면) 포함 |
| `GET` | `/api/games/openings` | 오프닝 패밀리 → 변화 2단계 게임 수 `[{family, count, variations: [{variation, count}]}]`. 많은 순, `variation: null`(기본형)은 맨 끝 |
| `GET` | `/api/games/openings/summary` | 오프닝 머리판 `{family, variation?, line?: {fen, moves}, wins, draws, losses, analyzedCount, avgAcpl?}`. 쿼리는 목록과 같은 `openingFamily`(필수)·`openingVariation`·`openingBase`. 목록의 결과·시간·분석 필터와 상관없이 그 오프닝 전체. `line`은 리체스 오프닝 표에 그 이름이 없으면 null, `avgAcpl`(내 쪽 cp loss 평균)은 분석한 게임이 없으면 null |
| `GET` | `/api/games/{id}` | 게임 상세(수순 + 수별 메모·변형선·화살표 + 분석 + 애칭/메모) |
| `POST` | `/api/games/from-pgn` | PGN 문자열로 게임 생성 (TimeControl·Event 태그로 시간 분류) |
| `GET` | `/api/games/import` | 외부 API 게임 가져오기 — SSE(`text/event-stream`). 쿼리: `source`, `username`, `since`, `until`, `max`, `timeCategory`, `rated`, `color`, `vs`. `since`·`until`이 둘 다 없으면 이 플랫폼·닉네임으로 마지막 저장한 게임 다음부터 오래된 순으로 `max`개(다시 부르면 이어서). 같은 플랫폼·닉네임 가져오기가 성공한 지 60초 안이면 429 + `Retry-After` |
| `GET` | `/api/games/import/status` | 가져오기 상태 `{latestGameAt?, cooldownRemainingSeconds}`. 쿼리: `source`, `username`(대소문자 무시). EventSource가 429를 읽지 못해 화면이 누르기 전에 쓴다 |
| `PUT` | `/api/games/{id}/annotations` | 수별 메모·변형선·화살표 저장 |
| `PUT` | `/api/games/{id}/note` | 게임 애칭·메모 저장 (빈 값은 지움) |
| `DELETE` | `/api/games/{id}` · `/batch` · `/all` | 개별 / 일괄 / 전체 삭제 |

### 분석

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `POST` | `/api/games/{gameId}/analysis` | 분석 결과 저장 |
| `GET` | `/api/games/{gameId}/analysis` | 분석 결과 조회 |
| `GET` | `/api/games/{gameId}/analysis/run` | 백엔드 Stockfish 분석 실행 — SSE(`progress` / `complete` 이벤트) |

### 폴더

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/folders` | 폴더 목록 + 게임 수 (생성 순) |
| `POST` | `/api/folders` | 폴더 생성 `{name, gameIds?}` → 201. 같은 이름 409 |
| `PATCH` | `/api/folders/{id}` | 이름 변경 |
| `DELETE` | `/api/folders/{id}` | 폴더 삭제 (게임은 남음) → 204 |
| `POST` / `DELETE` | `/api/folders/{id}/games` | 게임 넣기 / 빼기 (body: 게임 ID 배열) → 204 |

### 퍼즐

퍼즐 API는 `X-Visitor-Id` 헤더(브라우저가 만든 익명 UUID)로 방문자를 구분한다. 로그인이 없어서 인증이 아니라 풀이 기록을 나누는 데 쓴다.

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/puzzles/random` | 무작위 퍼즐 1개와 전체·남은 퍼즐 수. 쿼리: `theme`, `exclude`(직전 퍼즐 ID), `includeSolved`. 방문자가 결과를 낸 퍼즐은 뺀다. 낼 퍼즐이 없으면 `puzzle: null` |
| `GET` | `/api/puzzles/themes` | 테마별 퍼즐 수 (전체, 방문자가 안 푼 수) |
| `POST` | `/api/puzzles/{id}/attempts` | 풀이 결과 기록 `{outcome: SOLVED\|FAILED\|REVEALED, hintUsed}` → 204. 첫 기록만 남는다 |

### 패치 노트

글은 DB가 아니라 `docs/patch-notes/YYYY-MM-DD_*.md`를 빌드 때 리소스로 복사해 읽는다(`patchnote/` README).

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/patch-notes` | 목록, 최신 버전부터. `version`, `type`(`MAJOR`\|`MINOR`\|`PATCH`), `date`, `title`, `summary` — 본문은 없다 |
| `GET` | `/api/patch-notes/{version}` | 그 버전 글. 목록 필드 + `content`(마크다운 본문). 없는 버전 404, `1.2`처럼 틀린 모양 400 |

OpenAPI UI: springdoc(`/swagger-ui.html`).

---

## 개발 방식 (Claude Code)

이 저장소는 Claude Code로 개발한다. 규칙과 자동 검사는 모두 파일로 저장소에 들어 있다. 단계를 왜 이렇게 나눴는지는 [`docs/dev-workflow.md`](../docs/dev-workflow.md)에 있다.

| 위치 | 내용 |
|------|------|
| [`CLAUDE.md`](../CLAUDE.md) | 기술 스택, 헥사고날 규칙, 기능 개발 체크리스트, macOS·Windows 차이 |
| [`.claude/rules/`](../.claude/rules/) | 파일 종류별로 자동으로 읽히는 규칙 (frontmatter `paths`) |
| [`.claude/skills/`](../.claude/skills/) | 기능 개발·버그 수정 단계별 스킬 |
| [`.claude/hooks/`](../.claude/hooks/) | 편집·명령·커밋 때 도는 검사. 등록은 `.claude/settings.local.json` |

### 스킬

| 스킬 | 쓰는 때 |
|------|---------|
| `/feature-flow` | 새 화면·API·테이블이 생기는 기능. 시안 → 계약 → 구현 → 검증 → 마무리 순서로 진행한다. 그런 요청이면 Claude가 알아서 고른다 |
| `/bugfix` | 버그 수정. 재현 → 고치기 전에 실패하는 테스트 → 최소 수정 → `/verify` → 작업내역. 버그 수정 요청이면 Claude가 알아서 고른다 |
| `/mockup` | 새 화면이나 패널의 정적 HTML 시안 (`docs/mockups/`) |
| `/verify` | 바뀐 기능의 테스트, 실서버 Playwright 확인, PR 전 체크리스트 |
| `/patch-note` | 사용자가 체감하는 변화를 패치 노트로 (`docs/patch-notes/`) |

### 규칙

| 파일 | 다루는 것 |
|------|-----------|
| `kotlin.md` | 널 안전, 코루틴, 로깅, 상수 위치, enum과 sealed 선택 |
| `spring.md` | WebFlux, DI, 예외 |
| `database.md` | jOOQ + R2DBC |
| `architecture.md` | 새 기능을 둘 곳, 컨텍스트 간 참조, UseCase, DTO |
| `testing.md` | 백엔드·프론트엔드 테스트 |
| `be-fe-sync.md` | 백엔드와 프론트엔드가 함께 바꿔야 하는 값 |
| `react.md` | 상태, 타입, feature 경계 |
| `ui.md` | 네이티브 UI 금지, amber 테마 |
| `ui-text.md` | 화면 문구 문체(합니다체)와 표기 |
| `playwright.md` | 브라우저 시나리오 |
| `docs.md` | 작업내역 위치와 내용 |
| `patch-notes.md` | 패치 노트 양식, 예시, 용어집 |
| `glossary.md` | 사용자가 읽는 글에 새 표기를 쓸 때 용어집에 더할지 사용자에게 묻는 법 |

### 훅

모든 훅은 `run-hook.sh <이름>`을 거쳐 OS별로 갈린다. macOS는 `.claude/hooks/<이름>.sh`, Windows(Git Bash)는 `.claude/hooks/windows/<이름>.sh`를 실행한다. 훅을 고치면 두 판을 함께 맞춘다. Windows 판은 python이나 `frontend/node_modules`가 없으면 검사를 건너뛴다.

| 훅 | 이벤트 | 하는 일 |
|----|--------|---------|
| `bash-guard` | PreToolUse(Bash) | 재귀 삭제, force push, `.env` 읽기 같은 위험한 명령을 막거나 확인을 받는다 |
| `worklog-check` | PreToolUse(Bash) | 기능 브랜치(`feat/` `fix/` `update/` 등)에서 작업내역 없이 커밋하면 확인을 받는다 |
| `flyway-guard` | Pre·PostToolUse(Edit·Write) | 병합된 마이그레이션 수정을 막고, 마이그레이션을 고친 뒤 `generateJooq`를 알려 준다 |
| `test-style-guard` | PreToolUse(Edit·Write) | 백엔드 테스트에 JUnit `@Test`가 새로 들어오는 것을 막는다 |
| `domain-deps-check` | PostToolUse | `domain/`에 Spring·jOOQ·R2DBC import가 들어오면 경고한다 |
| `kotlin-conventions` | PostToolUse | `.block()`, `GlobalScope`, `@Autowired` 필드 주입, `!!`, `ResponseEntity` 등을 막는다 |
| `eslint-check` | PostToolUse | 편집한 프론트엔드 파일에 ESLint를 돌린다 |
| `tsc-check` | Stop | 턴이 끝날 때 프론트엔드 타입 검사를 한 번 돌린다 |
| `notify` | Notification·Stop | 데스크톱 알림 (macOS `osascript`, Windows 토스트) |
| `readme-check` | 등록 안 함 | 패키지 README가 없으면 경고한다. 등록 방법은 아래 |

`readme-check`를 쓰려면 `.claude/settings.local.json`의 `PostToolUse`(matcher `Edit|Write`)에 다음을 더한다. 막지 않고 경고만 한다.

```json
{ "type": "command", "command": "bash \"${CLAUDE_PROJECT_DIR}/.claude/hooks/run-hook.sh\" readme-check", "timeout": 10 }
```

### MCP 서버

- `postgres`(`.mcp.json`): 로컬 DB 조회. Claude Code를 띄운 셸에 `POSTGRES_*` 환경 변수가 있어야 한다
- `serena`(`.claude/settings.local.json`): LSP 기반 코드 분석. 경로가 macOS 기준이다
- `playwright`: 브라우저 확인

---

## 문서 규칙

- 작업마다 `docs/work-logs/{영역}/{브랜치명}_작업내역.md`에 무엇을, 왜 바꿨는지와 주요 파일을 남긴다([`.claude/rules/docs.md`](../.claude/rules/docs.md)). 작업내역은 당시 기록이라 이후 코드가 바뀌어도 고치지 않는다.
- 사용자가 체감하는 변화가 있으면 `docs/patch-notes/`에 패치 노트를 쓴다(`/patch-note`). 양식은 `TEMPLATE.md`, 표기는 `GLOSSARY.md`를 따른다.
- 아키텍처가 바뀌면 [`docs/architecture.md`](../docs/architecture.md)와 해당 패키지 README도 고친다.

---

## 디렉터리 요약

```
chessriend/
├── README.md             # 앱 소개, 시작하기
├── src/                  # 백엔드 (Kotlin) — 이 문서
│   ├── main/kotlin/...   # game/ + shared/  (패키지별 README 있음)
│   ├── main/resources/   # application.yml, db/migration/V1~V10, logback-spring.xml
│   └── test/kotlin/...   # Kotest + Testcontainers
├── frontend/             # React + TS (frontend/README.md)
├── monitoring/           # prometheus / loki / tempo / grafana 설정
├── docs/
│   ├── guide.md          # 사용 가이드
│   ├── work-logs/        # 작업 내역 (영역별 폴더)
│   ├── patch-notes/      # 패치 노트, 양식·예시·용어집
│   ├── mockups/          # 화면 시안 HTML
│   └── dev-workflow.md   # 기능 개발 흐름
├── .claude/              # Claude Code 규칙·스킬·훅 (hooks/ macOS, hooks/windows/ Windows)
├── docker-compose.yml    # postgres + 모니터링 스택
└── build.gradle.kts
```
