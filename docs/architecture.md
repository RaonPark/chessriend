# Architecture Overview

## Backend: Hexagonal Architecture

### 왜 Hexagonal인가?

체스 리뷰 앱은 외부 의존성이 많다:
- chess.com API, lichess API (게임 가져오기)
- Stockfish 엔진 (분석)
- PostgreSQL (저장)
- 프론트엔드 REST API (입력/출력)

Hexagonal Architecture를 사용하면 이 외부 의존성들을 **인터페이스(Port)** 뒤에 숨길 수 있다.
도메인 로직은 "lichess에서 가져오는지 chess.com에서 가져오는지" 모른다.
새 체스 사이트가 추가되어도 Adapter만 하나 더 만들면 된다.

### 레이어 규칙

```
Domain ← Port ← Adapter
(안쪽)          (바깥쪽)
```

- **의존성 방향은 항상 안쪽으로.** Adapter → Port → Domain 순으로 의존.
- Domain은 Spring, DB, HTTP 등 외부 프레임워크를 절대 import하지 않는다.
- Port는 인터페이스만 정의한다.
- Adapter가 Port를 구현하고, Spring Bean으로 등록한다.

### 각 도메인 모듈 구조

```
game/
├── domain/              # 순수 Kotlin. 외부 의존성 zero. Game, Move, Opening … + analysis/, puzzle/
├── application/         # UseCase 구현 — *Service, *Worker (ImportGameService 등)
├── port/
│   ├── in/              # Inbound Port - *UseCase 인터페이스 (ImportGameUseCase 등)
│   └── out/             # Outbound Port - GameRepository, ChessGameClient, ChessEngine, ChessRules …
└── adapter/
    ├── in/web/          # Inbound Adapter - REST Controller + DTO(*Response.kt)
    └── out/
        ├── persistence/ # jOOQ DSL + R2DBC
        ├── client/      # lichess · chess.com API
        ├── engine/      # Stockfish 프로세스 풀
        ├── chess/       # chesslib 체스 규칙 · 오프닝 표
        └── cache/       # 포지션 평가 캐시 (local · redis)
```

### 흐름 예시: "lichess에서 게임 가져오기"

```
GET /api/games/import?source=LICHESS&username=magnus

1. [GameController]       ← SSE (text/event-stream) 연결
2. [ImportGameService]    → 락 → 쿨다운 확인(429) → 기간이 없으면 since = 마지막 저장 게임 시각 + 오래된 순
                          → ChessGameClient.fetchGames(criteria)
3. [LichessClient]        → lichess NDJSON API 호출 (application/x-ndjson)
4.                        ← 게임 1개씩 스트리밍 수신
5. [ImportGameService]    → existsBySourceGameId() 중복 체크
6.                        → save() DB 저장
7. [GameController]       → GameResponse 변환, SSE로 클라이언트에 전달
8.                        (4~7 반복, 게임마다 실시간 전달)
9. [ImportGameService]    → 성공하면 같은 (플랫폼, 닉네임)에 60초 쿨다운 → 락 해제
```

화면은 `EventSource`라 429를 읽지 못한다. 그래서 `GET /api/games/import/status`(마지막 게임 시각·남은 쿨다운)를 먼저 조회해 버튼을 끈다.

### 흐름 예시: "분석 후 퍼즐 생성" (백그라운드 — 전술·내 실수)

```
분석 저장 (RunGameAnalysisService)
  → SchedulePuzzleGenerationUseCase.schedule(gameId)     ← 즉시 반환 (분석 응답은 기다리지 않음)

[PuzzleGenerationWorker]   종류마다 크기 제한 큐 하나 → 큐마다 단일 코루틴이 게임을 하나씩 처리
  ├ 할 일의 기준은 DB(생성 표시가 없거나 분석보다 오래된 게임). 큐가 넘치면 큐를 비운 뒤 20판씩 다시 가져온다
  ├ 서버 시작 시(ApplicationReadyEvent) 백필도 같은 방식
  └ 게임 분석이 엔진 풀을 다 쓰고 있으면 전술 퍼즐은 포지션마다 기다린다(AnalysisActivity)
[GeneratePuzzlesService]
  1. 상대 mistake/blunder 직후 내 차례 포지션 (반복 장면·캐슬링 권한 어긋난 장면 제외)
  2. PuzzleRules.startKind (리체스 퍼즐 생성기 규칙) → 메이트 / 우세 / 제외
  3. ChessEngine.evaluate (MultiPV 2)로 정답 수순 — 메이트는 메이트까지, 우세는 유일수(>35%p)가 이어지는 동안
  4. PuzzleThemeTagger.tag (보드 기하로 테마 판정) + 추크츠방(널 무브를 엔진으로 비교)
  5. PuzzleRepository.replaceForGame(TACTIC) (게임 퍼즐 교체 + 생성 완료 표시, 같은 수의 퍼즐은 ID 유지)
[GenerateMistakePuzzlesService]   ← 전술 큐와 따로 돈다 (장면마다 몇 분)
  1. 내 mistake/blunder 직전 내 차례 포지션
  2. CandidateEngine.analyze (전용 Stockfish 1개, 깊이 30 · 후보 5개)
  3. MistakePuzzleRules.grade → 정답(1순위) · 괜찮은 수(최선보다 20%p 미만 손해) · 실패, 1·2순위 3%p 미만이면 제외
  4. GamePhaseDivider (리체스 Divider 이식)로 오프닝·미들게임·엔드게임
  5. PuzzleRepository.replaceForGame(MISTAKE)

(헤더 X-Visitor-Id: 브라우저 익명 방문자 UUID)
GET  /api/puzzles/random?theme=FORK&exclude=12   → 이 방문자가 안 푼 무작위 퍼즐 (테마 필터·직전 퍼즐 회피)
GET  /api/puzzles/random?includeSolved=true      → 푼 퍼즐도 포함 (다 풀고 "다시 풀기")
GET  /api/puzzles/random?mode=MISTAKE&phase=ENDGAME → 내 실수 퍼즐 (classification=blunder|mistake, phase 필터)
GET  /api/puzzles/themes                          → 전술 퍼즐 테마별 전체/안 푼 퍼즐 수
GET  /api/puzzles/mistake-counts                  → 내 실수 퍼즐 분류별·단계별 전체/안 푼 수
POST /api/puzzles/{id}/attempts                   → 결과 기록 (SOLVED/FAILED/REVEALED, 첫 결과만)
```

- 퍼즐은 게임에 종속된다(`puzzles.game_id` FK `ON DELETE CASCADE`). 별도 애그리게이트가 아니라 `game/domain/puzzle/` 하위 패키지로 둔다.
- 같은 장면이 전술 퍼즐과 내 실수 퍼즐 둘 다 될 수 있어 유일 키는 `(game_id, mode, move_index)`, 생성 표시(`puzzle_generations`)도 `(game_id, mode)`다.
- 내 실수 퍼즐은 정답 판정을 생성 때 굳혀 둔다(후보 5개와 각 판정을 `candidates` JSONB로 저장). 풀 때는 엔진을 기다리지 않고, 후보에 없는 수는 실패다.
- 전술 테마는 엔진이 알려주지 않으므로 체스 규칙 어댑터(`ChesslibPuzzleThemeTagger`, 리체스 lichess-puzzler 규칙 이식)가 판정한다. 도메인은 테마 enum(`PuzzleTheme`)만 안다.
- **풀이 기록(`puzzle_attempts`)은 방문자 단위**다. 프론트가 localStorage 에 만든 UUID(`VisitorId`)를 헤더로 보낸다. 인증이 아니라 "이 브라우저가 푼 퍼즐"을 구분하는 표식일 뿐이라, 브라우저 데이터를 지우면 처음부터 다시 나온다. 로그인한 사용자에 묶는 일은 데이터 분리(로그인 3차)에서 한다.
  - 결과는 정해지는 순간(첫 오답 = FAILED) 한 번만 기록한다(PK `visitor_id, puzzle_id` + `ON CONFLICT DO NOTHING`). 그래서 틀린 뒤 건너뛰어도 다시 나오지 않는다.
  - 재분석으로 퍼즐을 다시 만들어도 같은 종류·같은 수(`game_id, mode, move_index`)의 퍼즐은 UPSERT 로 ID 를 유지해 기록이 사라지지 않는다. 퍼즐이 지워지면 기록도 CASCADE 로 지워진다.

### 두 번째 컨텍스트: `patchnote/` (DB 없는 읽기 전용)

```
docs/patch-notes/2026-12-12_*.md      ← 정본 (front matter: version·date·title·summary)
  → processResources 가 classpath patch-notes/ 로 복사 (build.gradle.kts)
[ClasspathPatchNoteSource]  port/out PatchNoteSource 구현 — 첫 조회 때 한 번 읽어 메모리에 둔다
[PatchNoteService]          최신 버전부터 정렬, 없는 버전이면 PatchNoteNotFoundException(404)

GET /api/patch-notes            → 목록 (본문 없음)
GET /api/patch-notes/{version}  → 그 버전 글 + 마크다운 본문
```

- 게임과 상관없이 혼자 동작하므로 `game/` 안이 아니라 최상위 컨텍스트로 뒀다(2026-12-12). `game`의 코드를 import하지 않는다.
- **DB 대신 마크다운 리소스를 읽는다.** 패치 노트는 이미 저장소에 마크다운으로 쓰고 있었고, 코드와 같은 커밋으로 함께 배포돼야 한다. 테이블에 두면 같은 글을 마이그레이션이나 시드로 한 번 더 옮겨 적어야 하고, 글을 고치는 관리 화면도 필요 없다. 그래서 `adapter/out/persistence/` 대신 `adapter/out/markdown/`이 port/out을 구현한다 — 나중에 DB로 옮겨도 이 어댑터만 바꾸면 된다.
- 버전(`PatchVersion`)은 게임 패치처럼 `큰.중간.작은`이다. 종류(대규모 업데이트·업데이트·패치)는 따로 적지 않고 버전 모양에서 정한다(x.0.0 / x.y.0 / 그 밖). 올리는 규칙은 `docs/patch-notes/TEMPLATE.md`.
- 프론트는 주소에 버전을 넣지 않는다(`/patch-notes` 하나). 마지막으로 본 버전은 브라우저 localStorage에 두고, 더 새 글이 있으면 상단 메뉴에 N을 띄운다. 로그인하지 않아도 보는 화면이라 서버에 저장하지 않는다.

### 세 번째 컨텍스트: `user/` (사용자·로그인)

```
브라우저 → GET /api/auth/oauth2/authorization/google → 구글 → GET …/callback/google
[SocialLoginHandler]   구글 프로필 → LoginService.login → 쿠키 두 개 → 302 /
[users · user_identities · login_sessions]

이후 요청: access_token 쿠키(JWT 15분) → AccessTokenContextRepository → Principal.name = 사용자 ID
401이면 프론트가 POST /api/auth/refresh (refresh_token 쿠키 → login_sessions 확인) → 같은 요청을 다시 보낸다
```

이메일 가입은 `email_signups`에 잠시 두었다가 메일로 보낸 코드를 확인한 뒤에만 `users`에 넣는다. 확인이 끝난 다음(쿠키, 재발급)은 구글 로그인과 같다.

- **같은 이메일은 한 계정이다.** 지금 그 이메일의 주인임이 확인된 경우(Gmail·Workspace 구글 계정, 우리가 보낸 코드나 링크)에만 잇는다. 그 밖의 구글 계정은 주소의 옛 주인일 수 있어 자동으로 잇지 않는다.
- **로그인한 채로 구글을 이을 때는 이메일을 보지 않는다.** 대신 비밀번호를 다시 확인하고, 누구의 연결인지를 구글에 보내는 `state`와 함께 서버 세션에 적는다. 콜백 주소는 로그인과 같고, `state`가 맞고 시작한 사람이 아직 로그인해 있으면 연결로 처리해 `/account?google=…`로 보낸다(`GoogleLinkFlow`).
- **비밀번호를 바꾸거나 구글을 끊으면 다른 기기를 모두 로그아웃시킨다.** 지금 브라우저에는 새 로그인을 준다.
- **토큰을 헤더가 아니라 쿠키에 담는다.** 가져오기·분석이 `EventSource`라 헤더를 붙일 수 없고, HttpOnly 쿠키는 스크립트가 읽지 못한다. 대신 CSRF 검사가 필요하다(`XSRF-TOKEN` 쿠키 → `X-XSRF-TOKEN` 헤더).
- **짧은 JWT + DB에 저장한 리프레시 토큰.** JWT만 쓰면 로그아웃해도 만료 전까지 살아 있다. 재발급 때 DB를 확인하므로 늦어도 15분 안에 끊긴다.
- **`oauth2ResourceServer()` 대신 `ServerSecurityContextRepository`를 직접 둔다.** 그 설정은 토큰이 있는 요청의 CSRF 검사를 끄고, 만료된 토큰이 오면 공개 경로와 재발급까지 401로 막는다.
- **접근 규칙도 이 컨텍스트에 둔다.** `shared/`는 컨텍스트를 import할 수 없다. 공개 경로를 뺀 모든 경로가 로그인을 요구한다.
- 지금은 로그인 여부만 확인한다. 게임·폴더·메모·퍼즐 기록은 아직 사용자별로 나뉘지 않아 **나누기 전에는 공개 배포하지 않는다.**

### SSE (Server-Sent Events) 스트리밍

게임 import는 **end-to-end 스트리밍** 구조:

```
lichess API          Backend                    Frontend
    │                    │                          │
    │──NDJSON 게임1──→  │                          │
    │                    │──중복체크──→ DB           │
    │                    │──save────→ DB            │
    │                    │──SSE event──────────→    │  ← 게임1 표시
    │──NDJSON 게임2──→  │                          │
    │                    │──중복체크──→ DB           │
    │                    │──(중복 skip)             │
    │──NDJSON 게임3──→  │                          │
    │                    │──save────→ DB            │
    │                    │──SSE event──────────→    │  ← 게임3 표시
    │                    │                          │
```

**왜 SSE인가:**
- WebFlux의 `Flow<T>` + `text/event-stream`으로 별도 라이브러리 없이 지원
- lichess NDJSON 스트리밍을 끊지 않고 클라이언트까지 전달
- 수백 게임 import 시 전체 완료 대기 없이 실시간 진행 표시 가능
- 서버→클라이언트 단방향 스트리밍에 적합 (GraphQL Subscription은 과도함)

**프론트엔드 연동:** `features/game/hooks/useGameImport.ts`가 `EventSource`로 구독한다.

**curl 테스트:**
```bash
curl -N "http://localhost:8081/api/games/import?source=LICHESS&username=magnus&max=5"
```

### 캐시 · 복원력 아키텍처 (Local vs Redis 전환)

엔진 과부하(Stockfish CPU 점유)와 외부 API(Lichess · Chess.com) 과도한 호출·차단을 막기 위해 캐시·Rate Limiter·분산 락을 인터페이스 뒤에 두고 `chessriend.infra.store` 프로퍼티(`local` | `redis`)로 구현체를 전환한다.

```
[StockfishEngineAdapter]
  ├── PositionEvalCache (port/out)
  │     ├── local (기본): Caffeine L1 + PostgreSQL position_eval_cache L2
  │     └── redis (운영): ReactiveStringRedisTemplate (TTL 기반 공유 캐시, fail-open)
  └── StockfishEnginePool (Bulkhead: 대기열 상한 + 대기 타임아웃 + 취소 시 stop 재사용)

[RunGameAnalysisService]
  ├── 동일 gameId Single-flight 합치기 (진행 중 분석 공유, 마지막 구독자 이탈 시에만 취소)
  └── AnalysisLimiter — 방문자·IP별 동시 분석 수 (서버 메모리)

[LichessClient / ChessComClient] → [ExternalApiClientSupport]
  ├── WebClient Netty connect/response 타임아웃
  ├── Outbound RateLimiter (local: Caffeine / redis: Lua 원자 스크립트)
  ├── 429는 Retry-After가 있을 때만 재시도 · 5xx 지수 백오프 재시도
  └── 소스별 3-상태 CircuitBreaker (404는 장애 비집계)

[ImportGameService]
  ├── DistributedLock (local: 인메모리 / redis: SET NX PX + Lua 토큰 검증 해제)으로 동일 대상 중복 임포트 차단
  └── Cooldown (local: Caffeine / redis: SET PX + PTTL, fail-open) — 성공한 가져오기 뒤 60초 같은 대상 차단
```

- **모니터링 스택 분리**: `docker-compose.yml`에서 Prometheus·Loki·Tempo·Grafana는 `profiles: ["monitoring"]`, Redis는 `profiles: ["redis"]`로 분리해 평소 로컬 개발은 PostgreSQL만 가볍게 띄운다. Spring도 `monitoring` 프로파일일 때만 Loki 푸시와 OTLP 트레이싱을 켠다.

## Frontend: Feature-based Structure

### 구조

```
frontend/src/
├── app/                # 앱 셸 (providers, router, Layout, queryClient)
├── features/           # 기능 단위 폴더
│   ├── auth/           # 로그인 페이지·계정 메뉴·로그인해야 열리는 라우트
│   ├── openpage/       # 로그인 전 첫 화면 (기능별 예시 화면)
│   ├── game/           # 게임 목록·가져오기·복기(보드·기보·분석·메모)·폴더
│   ├── puzzle/         # 전술 퍼즐 (내 게임에서 상대가 실수한 순간 풀기 — 보드 + 패널)
│   ├── patchnote/      # 패치 노트 (버전 목록 + 글, 상단 메뉴 N 표시, 푸터 버전 링크)
│   └── settings/       # 브라우저별 사용자 설정 (헤더 다이얼로그, localStorage — 테마·엔진 최선수 화살표·수 피드백)
├── shared/             # 공유 코드
│   ├── api/            # API 클라이언트 (apiFetch — CSRF·토큰 재발급, ApiError)
│   ├── components/     # Dropdown, ConfirmDialog, ContextMenu 등 공통 UI
│   ├── hooks/          # useConfirm
│   └── types/          # PagedResponse 등 공용 타입
├── test/               # vitest setup, MSW 핸들러
├── App.tsx
└── main.tsx
```

> 처음 계획했던 `analysis/`, `review/` feature는 따로 두지 않고 `game/` 안에 합쳤다(분석·복기 모두 게임 상세 화면의 일부). 자세한 구조는 [`frontend/README.md`](../frontend/README.md).

### 핵심 라이브러리

| 라이브러리 | 역할 | 설명 |
|-----------|------|------|
| **chess.js** | 체스 로직 | 수 이동 검증, FEN/PGN 파싱, 체크/체크메이트 판정 |
| **react-chessboard** | 보드 UI | 드래그앤드롭, 화살표, 하이라이트 지원 체스보드 컴포넌트 |
