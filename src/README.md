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
| Auth | Spring Security — 구글 OIDC 로그인, JWT 쿠키 + DB 리프레시 토큰, CSRF 쿠키 |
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

바운디드 컨텍스트는 `game`(게임·분석·폴더·퍼즐), `user`(사용자·로그인), `patchnote`(앱 안 패치 노트) 세 개이고, 공통 코드는 `shared`에 있다. 새 기능을 둘 곳은 [`.claude/rules/architecture.md`](../.claude/rules/architecture.md)에 정해 두었다.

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
├── user/                  # 사용자·로그인, 경로별 접근 규칙 → README
│   ├── domain/            # User, Account, SocialProfile, LoginTokens
│   ├── application/       # 로그인·가입·재설정·계정 서비스, 횟수 제한, AuthProperties
│   ├── port/              # in: 로그인·세션·내 정보·계정 / out: Repository, AccessTokenIssuer
│   └── adapter/
│       ├── in/web/        # AuthController, EmailAuthController, UserController, AccountController, 쿠키
│       ├── in/security/   # SecurityConfig, 구글 로그인·연결 처리
│       └── out/           # persistence/ jOOQ, token/ JWT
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
| [`user`](main/kotlin/org/raonpark/chessriend/user/README.md) | 구글·이메일 로그인, 쿠키·토큰 수명, 접근 규칙, CSRF 주의사항 |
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
| V12 | `puzzles.mode`(전술·내 실수)와 내 실수 퍼즐 컬럼, 퍼즐 생성 표시를 종류별로 |
| V13 | `users`, `user_identities`(구글 계정 연결), `login_sessions`(리프레시 토큰 해시) |
| V14 | `users.password_hash`, `email_signups`(코드 확인을 기다리는 가입), `password_resets`(재설정 링크 해시) |
| V15 | `user_identities.email`(연결된 구글 계정의 주소, 화면 표시용) |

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

루트 `.env`(예시: `.env.example`)와 `application.yml`을 사용한다(`springboot4-dotenv`로 `.env` 로드. 같은 이름의 환경 변수가 있으면 환경 변수가 이긴다).

| 변수 | 기본값 | 용도 |
|------|--------|------|
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | (없음) | 구글 로그인 키([아래](#구글-로그인-키-만들기)). 없으면 앱은 뜨고 구글 로그인만 실패한다 |
| `CHESSRIEND_WEB_BASE_URL` | `http://localhost:5173` | 브라우저가 여는 웹 주소. 구글 리디렉션 주소와 쿠키 `Secure`를 정한다 |
| `CHESSRIEND_JWT_SECRET` | 시작할 때 무작위 | 액세스 토큰 서명 키(32바이트 이상). 서버를 여러 대 띄우면 같은 값을 넣는다 |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | (없음) | 인증 메일을 보낼 Gmail 주소와 앱 비밀번호([아래](#인증-메일-보내기)). 없으면 앱은 뜨고 메일 발송만 실패한다 |
| `MAIL_HOST` / `MAIL_PORT` / `MAIL_FROM` | `smtp.gmail.com` / `587` / `MAIL_USERNAME` | 다른 메일 서비스로 바꿀 때 고친다 |
| `LICHESS_API_TOKEN` | (없음) | Lichess API 토큰. 없으면 미인증(분당 20회 제한) |
| `CHESS_ENGINE_PATH` | `/opt/homebrew/bin/stockfish` | 백엔드 Stockfish 바이너리 경로 |
| `CHESS_ENGINE_DEPTH` | `18` | 분석 깊이 (프론트 `features/puzzle/constants.ts`의 `PUZZLE_EVAL_DEPTH`와 동기 유지) |
| `CHESS_ENGINE_MULTI_PV` | `2` | 한 번에 계산하는 후보 수. 유일수 판정과 퍼즐 생성에 2개를 쓴다 |
| `CHESS_ENGINE_POOL_SIZE` | `2` | 동시 분석 프로세스 수. 서버 vCPU에 맞춘다([아래](#엔진-풀-크기-정하기)) |
| `CHESS_ENGINE_THREADS` / `CHESS_ENGINE_HASH_MB` / `CHESS_ENGINE_TIMEOUT_MS` | `1` / `128` / `15000` | 프로세스당 스레드·해시·포지션 타임아웃 |
| `CHESS_ANALYSIS_VISITOR_CONCURRENT` / `CHESS_ANALYSIS_IP_CONCURRENT` | `1` / `2` | 방문자당 / 같은 IP당 동시 분석 수. 0이면 끔 |
| `CHESS_PUZZLE_BACKFILL_ON_STARTUP` | `true` | 서버 시작 시 퍼즐이 없는 분석 게임의 퍼즐 생성 |
| `CHESS_PUZZLE_QUEUE_CAPACITY` / `CHESS_PUZZLE_REFILL_BATCH_SIZE` | `100` / `20` | 퍼즐 종류마다 메모리에서 기다리는 게임 수 / DB에서 한 번에 가져오는 게임 수 |
| `SERVER_FORWARD_HEADERS_STRATEGY` | `none` | 프록시 뒤에 배포하면 `framework`([아래](#프록시-뒤에-배포할-때)) |
| `POSTGRES_*` | `chessriend` / `localhost:5432` | DB 접속(docker-compose 기본값과 동일) |

> `.env`에는 시크릿이 들어갈 수 있으므로 커밋 금지(`.gitignore` 등록됨). 훅 `bash-guard.sh`가 `.env` 읽기를 차단한다.

### 구글 로그인 키 만들기

1. [Google Cloud Console](https://console.cloud.google.com) → API 및 서비스 → 사용자 인증 정보에서 OAuth 클라이언트 ID(웹 애플리케이션)를 만든다.
2. 승인된 리디렉션 URI에 `http://localhost:5173/api/auth/oauth2/callback/google`을 넣는다. 배포할 때는 앞부분을 `CHESSRIEND_WEB_BASE_URL`과 같게 한다.
3. 클라이언트 ID와 보안 비밀번호를 `.env`에 적고 백엔드를 다시 띄운다.

### 인증 메일 보내기

가입 코드와 비밀번호 재설정 링크를 SMTP로 보낸다. 지금은 Gmail을 쓰고, 공개 배포할 때 도메인을 사서 Resend 같은 발송 서비스로 `MAIL_*`만 바꾼다.

1. 보낼 구글 계정에 2단계 인증을 켜고 [앱 비밀번호](https://myaccount.google.com/apppasswords) 16자리를 만든다. 계정 비밀번호로는 보낼 수 없다.
2. `.env`에 `MAIL_USERNAME`(Gmail 주소)과 `MAIL_PASSWORD`(16자리)를 적고 백엔드를 다시 띄운다. 이 주소가 받는 사람에게 보낸 사람으로 보인다.

실제로 보내지 않고 확인하려면 테스트용 메일함을 쓴다([`.claude/rules/playwright.md`](../.claude/rules/playwright.md)).

### 엔진 풀 크기 정하기

`CHESS_ENGINE_POOL_SIZE = vCPU − 2` (최소 1). 하나는 내 실수 퍼즐 전용 엔진, 하나는 JVM·DB 몫이다. 기본값 2는 4 vCPU 기준이다.

| vCPU | 풀 크기 | 엔진 해시 메모리 (풀 × 128MB + 256MB) |
|------|--------|------|
| 2 | 1 | 384MB |
| 4 | 2 | 512MB |
| 8 | 6 | 1,024MB |

- 엔진 프로세스는 최대 `풀 크기 + 1`개이고 하나가 코어 하나를 쓴다. `CHESS_ENGINE_THREADS`를 올리면 분석 프로세스마다 그만큼 코어를 더 쓰므로 1로 둔다.
- 해시 256MB는 내 실수 퍼즐 전용 엔진 몫이다. 메모리가 모자라면 `CHESS_ENGINE_HASH_MB`를 먼저 줄인다.

### 프록시 뒤에 배포할 때

nginx·로드밸런서 뒤에서는 모든 요청이 프록시 IP로 보여, 그대로 두면 방문자 전체를 합쳐 동시에 2건만 분석할 수 있고 인증 메일은 1시간에 20통, 이메일 로그인은 10분에 100번, 가입 코드 확인은 하루 50번에서 막힌다.

1. `SERVER_FORWARD_HEADERS_STRATEGY=framework`로 바꾼다.
2. 프록시가 클라이언트가 보낸 `X-Forwarded-For`를 **덮어쓰게** 한다(nginx: `proxy_set_header X-Forwarded-For $remote_addr;`). 이어 붙이면 IP를 속여 한도를 피할 수 있다.
3. 백엔드 포트(8081)는 프록시에서만 닿게 막는다.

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

`/api/auth/**`와 `/api/patch-notes/**`, `/actuator/health`·`/actuator/prometheus`만 로그인 없이 열린다. 나머지는 로그인하지 않으면 401이다. GET이 아닌 요청은 `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보내야 하고, 없으면 403이다.

### 로그인

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/auth/oauth2/authorization/google` | 구글 로그인 시작 → 302. 브라우저로 연다(fetch 아님) |
| `GET` | `/api/auth/oauth2/callback/google` | 구글이 돌려보내는 주소. 성공 302 `/`, 실패 302 `/login?error=google`(그 이메일의 계정이 이미 있으면 `error=registered`). 연결하러 다녀왔으면 302 `/account?google=linked\|used\|failed` |
| `POST` | `/api/auth/refresh` | 액세스 토큰 재발급 → 204. 로그인이 끝났으면 401 |
| `POST` | `/api/auth/logout` | 로그아웃 → 204 (이미 로그아웃이어도 204) |
| `POST` | `/api/auth/signup` | 이메일 가입 시작, 코드 메일 발송 `{email, password}` → 201 `{signupId, resendAfterSeconds}`. 메일 발송 실패 503 |
| `POST` | `/api/auth/signup/resend` | 코드 다시 받기 `{signupId}` → `{resendAfterSeconds}`. 없는 가입 410 |
| `POST` | `/api/auth/signup/verify` | 코드 확인 후 로그인 `{signupId, code}` → 204. 틀림 400, 만료·5번 틀림 410, 새 코드를 받아 가며 너무 많이 틀림 429 |
| `POST` | `/api/auth/login` | 이메일 로그인 `{email, password}` → 204. 틀림 401, 너무 많이 틀림 429 |
| `POST` | `/api/auth/password-reset` | 재설정 메일 요청 `{email}` → 204 (가입되지 않은 이메일이어도 같다) |
| `POST` | `/api/auth/password-reset/confirm` | 새 비밀번호 `{token, password}` → 204, 모든 기기 로그아웃. 만료됐거나 쓴 링크 410 |
| `GET` | `/api/users/me` | 로그인한 사용자 `{id, email, nickname}` |
| `PATCH` | `/api/users/me` | 닉네임 변경 `{nickname}` → 바뀐 사용자. 비었거나 50자 초과 400 |
| `GET` | `/api/users/me/account` | 로그인 수단 `{hasPassword, google}`. `google`은 `{email}` 또는 null(연결 안 됨) |
| `POST` | `/api/users/me/password` | 비밀번호 변경 `{currentPassword, newPassword}` → 204, 다른 기기 로그아웃. 틀림 400, 너무 많이 틀림 429 |
| `POST` | `/api/users/me/google/link` | 구글 연결 시작 `{password}` → `{authorizationUrl}`(브라우저가 이동할 주소). 틀림 400, 429 |
| `POST` | `/api/users/me/google/unlink` | 구글 연결 끊기 `{password}` → 204, 다른 기기 로그아웃. 틀렸거나 비밀번호가 없음 400, 429 |

메일을 보내는 세 주소는 너무 자주 부르면 429와 `Retry-After`를 준다. 횟수는 [`user/README.md`](main/kotlin/org/raonpark/chessriend/user/README.md)에 있다.

### 게임

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/games` | 게임 목록(페이지네이션, 필터·분석 요약·폴더 태그·마지막 장면 포함) |
| `GET` | `/api/games/openings` | 오프닝 패밀리 → 바리에이션 2단계 게임 수 (많은 순, 기본형은 맨 끝) |
| `GET` | `/api/games/openings/summary` | 고른 오프닝 전체의 머리판(수순·전적·분석한 게임 수·평균 cp loss) |
| `GET` | `/api/games/{id}` | 게임 상세(수순·메모·변형선·화살표·분석·애칭/메모) |
| `POST` | `/api/games/from-pgn` | PGN 문자열로 게임 생성 (`TimeControl`·`Event` 태그로 시간 분류) |
| `GET` | `/api/games/import` | 외부 API 게임 가져오기 — SSE(`text/event-stream`) |
| `GET` | `/api/games/import/status` | 플랫폼·닉네임별 마지막 게임 시각과 남은 쿨다운 조회 |
| `PUT` | `/api/games/{id}/annotations` | 수별 메모·변형선·화살표 저장 |
| `PUT` | `/api/games/{id}/note` | 게임 애칭·메모 저장 (빈 값은 지움) |
| `DELETE` | `/api/games/{id}` · `/batch` · `/all` | 개별 / 일괄 / 전체 삭제 |

- **`GET /api/games` 쿼리**: `page`, `size`, `source`, `timeCategory`(복수 가능), `analyzed`(`true`면 분석을 저장한 게임만), `outcome`(소유자 관점 `WIN`/`LOSS`/`DRAW`), `ratingBand`(`UNRATED` 포함), `openingFamily`, `openingVariation`, `openingBase`, `folderId`. `openingVariation`·`openingBase`는 `openingFamily`가 필요하며 둘을 함께 보내면 400. `openingVariation`은 하위 변화까지, `openingBase=true`는 변화 이름이 없는 게임(기본형)만.
- **`GET /api/games/openings/summary` 쿼리**: `openingFamily`(필수), `openingVariation`, `openingBase`. 목록 필터와 무관하게 그 오프닝 전체로 집계. `line`(대표 라인)은 이름이 오프닝 표에 없으면, `avgAcpl`은 분석한 게임이 없으면 `null`.
- **`GET /api/games/import` 쿼리·제약**: `source`, `username`, `since`, `until`, `max`, `timeCategory`, `rated`, `color`, `vs`. `since`·`until`이 모두 없으면 마지막 저장 게임 다음부터 오래된 순으로 `max`개 이어 받는다. 같은 `(source, username)` 성공 후 60초 안에는 `429` + `Retry-After`.
- **`GET /api/games/import/status` 쿼리**: `source`, `username`(대소문자 무시). `EventSource`가 `429`를 읽지 못하므로 화면이 요청 전에 조회한다.

### 분석

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/games/{gameId}/analysis` | 분석 결과 조회 |
| `GET` | `/api/games/{gameId}/analysis/run` | 백엔드 Stockfish 분석 실행 — SSE(`progress` / `complete` 이벤트). 저장까지 서버가 한다 |
| `GET` | `/api/games/{gameId}/analysis/run/status` | 지금 분석을 시작할 수 있는지 `{blockedBy}` |

- **`GET …/run` 쿼리·제약**: `visitorId`(필수, `EventSource`가 헤더를 못 붙여 쿼리로 받는다). 방문자·IP의 동시 분석 수를 넘으면 `429` + `Retry-After`. 같은 게임이 분석 중이면 합류하고, 이미 분석한 게임이면 저장된 결과를 바로 준다(둘 다 한도에서 뺀다).
- **`GET …/run/status`**: `X-Visitor-Id` 헤더 필수. 다른 게임을 분석하고 있으면 `blockedBy`가 `CONCURRENT_LIMIT`, 시작할 수 있으면 `null`.

### 폴더

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/folders` | 폴더 목록 + 게임 수 (생성 순) |
| `POST` | `/api/folders` | 폴더 생성 `{name, gameIds?}` → 201. 같은 이름 409 |
| `PATCH` | `/api/folders/{id}` | 이름 변경 |
| `DELETE` | `/api/folders/{id}` | 폴더 삭제 (게임은 남음) → 204 |
| `POST` / `DELETE` | `/api/folders/{id}/games` | 게임 넣기 / 빼기 (body: 게임 ID 배열) → 204 |

### 퍼즐

퍼즐 API는 `X-Visitor-Id` 헤더(브라우저가 만든 익명 UUID)로 방문자를 구분한다. 인증이 아니라 풀이 기록을 나누는 데 쓰고, 아직 로그인한 사용자와 이어져 있지 않다.

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/puzzles/random` | 무작위 퍼즐 1개와 전체·남은 퍼즐 수. 쿼리: `mode`(`TACTIC`\|`MISTAKE`), `theme`(전술), `classification`·`phase`(내 실수), `exclude`(직전 퍼즐 ID), `includeSolved`. 방문자가 결과를 낸 퍼즐은 뺀다. 낼 퍼즐이 없으면 `puzzle: null` |
| `GET` | `/api/puzzles/themes` | 전술 퍼즐의 테마별 수 (전체, 방문자가 안 푼 수) |
| `GET` | `/api/puzzles/mistake-counts` | 내 실수 퍼즐의 분류별·장면 단계별 수 (전체, 방문자가 안 푼 수) |
| `POST` | `/api/puzzles/{id}/attempts` | 풀이 결과 기록 `{outcome: SOLVED\|FAILED\|REVEALED, hintUsed}` → 204. 첫 기록만 남는다 |

### 패치 노트

글은 DB가 아니라 `docs/patch-notes/YYYY-MM-DD_*.md`를 빌드 때 리소스로 복사해 읽는다(`patchnote/` README).

| 메서드 | 경로 | 설명 |
|--------|------|------|
| `GET` | `/api/patch-notes` | 목록, 최신 버전부터. `version`, `type`(`MAJOR`\|`MINOR`\|`PATCH`), `date`, `title`, `summary` — 본문은 없다 |
| `GET` | `/api/patch-notes/{version}` | 그 버전 글. 목록 필드 + `content`(마크다운 본문). 없는 버전 404, `1.2`처럼 틀린 모양 400 |

OpenAPI UI: springdoc(`/swagger-ui.html`). `http://localhost:5173`에서 로그인한 브라우저로 연다.

---

## 개발 방식 (Claude Code)

이 저장소는 Claude Code로 개발한다.

- 프로젝트 규칙·체크리스트: [`CLAUDE.md`](../CLAUDE.md)
- 개발 흐름과 설계 원칙: [`docs/dev-workflow.md`](../docs/dev-workflow.md)
- 스킬·규칙·훅·MCP 상세 목록: [`docs/claude-setup.md`](../docs/claude-setup.md)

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
│   ├── main/kotlin/...   # game/ + patchnote/ + shared/  (패키지별 README 있음)
│   ├── main/resources/   # application.yml, db/migration/V1~V11, logback-spring.xml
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
