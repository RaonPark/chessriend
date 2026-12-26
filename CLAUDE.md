# Chessriend - Chess Game Review App

chess.com / lichess.org에서 자신의 게임을 PGN으로 가져와 분석하고, 메모를 작성할 수 있는 체스 리뷰 앱.
"내 게임이니까 더 애정을 가질 수 있게" 만드는 것이 핵심 철학.

## Tech Stack

- **Backend**: Kotlin 2.3.20 + Spring Boot 4.0.5 (Java 25), WebFlux + Coroutines
- **Frontend**: React 19.2.5 + TypeScript 6.0.2 + Vite 8.0.8 + Tailwind CSS 4.2, TanStack Query 5 + Zustand 5 + React Router 7
- **Database**: PostgreSQL (R2DBC) + jOOQ 3.19 (type-safe SQL builder) + Flyway 11
- **Build**: Gradle 9.4.1 (Kotlin DSL) / pnpm 10
- **Chess**
  - 프론트: chess.js + react-chessboard + Stockfish WASM(`@lichess-org/stockfish-web`) — 실시간 평가·변형선
  - 백엔드: chesslib(SAN→FEN, 공격자/방어자 계산) + 네이티브 Stockfish(UCI 프로세스 풀) — 게임 일괄 분석·퍼즐 생성
- **Test**: Kotest 6 + MockK + Testcontainers + MockWebServer / Vitest 4 + Testing Library + MSW
- **Observability**: Prometheus · Loki · Tempo · Grafana (`docker-compose.yml`, `monitoring/`) — compose·Spring 모두 `monitoring` 프로파일일 때만 켜진다

## Behavioral Rules

- State assumptions explicitly before implementing. If uncertain, ask.
- If multiple interpretations exist, present them — don't pick silently.
- Ambiguous scope? Ask whether it's backend (Kotlin), frontend (React), or both.
  - Layer keywords: "도메인"→`domain/`, "유스케이스"→`application/`, "포트"→`port/`, "컨트롤러/API"→`adapter/in/web/`, "레포지토리/DB"→`adapter/out/persistence/`, "클라이언트/외부API"→`adapter/out/client/`, "엔진/Stockfish"→`adapter/out/engine/`, "체스 규칙/chesslib"→`adapter/out/chess/`
- If a simpler approach exists, say so. Push back when warranted.
- Transform tasks into verifiable goals:
  - "Fix bug" → "Write reproducing test → make it pass"
  - "Add feature" → "Write test → implement → verify pass"
- Multi-step tasks, plan first:
  1. [Step] → verify: [check]
  2. [Step] → verify: [check]

## Architecture: Hexagonal (Ports & Adapters)

Domain은 외부 의존성 zero. 의존 방향은 항상 바깥 → 안쪽. 바운디드 컨텍스트는 `game/`(게임·분석·폴더·퍼즐), `user/`(사용자·로그인·경로별 접근 규칙), `patchnote/`(앱 안 패치 노트 — DB 없이 `docs/patch-notes`의 마크다운을 리소스로 읽는다). 아래 트리는 `game/`. 새 기능을 둘 곳과 컨텍스트 간 참조 규칙은 `.claude/rules/architecture.md`.

```
game/
├── domain/               # 엔티티, 값 객체 (순수 비즈니스 로직)
│   ├── analysis/         # 수 분류(MoveClassifier)·게임 분석 요약
│   └── puzzle/           # 퍼즐 출제 규칙·전술 테마
├── application/          # UseCase 구현 (*Service, PuzzleGenerationWorker, OpeningClassifier·OpeningReclassificationWorker)
├── port/
│   ├── in/               # UseCase 인터페이스
│   └── out/              # Repository, ChessGameClient, ChessEngine, ChessRules, PuzzleThemeTagger, OpeningBook
└── adapter/
    ├── in/web/           # REST Controller + DTO(*Response.kt)
    └── out/
        ├── persistence/  # jOOQ DSL + R2DBC DatabaseClient
        ├── client/       # lichess / chess.com API 클라이언트
        ├── engine/       # Stockfish UCI 프로세스 풀
        └── chess/        # chesslib 기반 체스 규칙·퍼즐 테마 판정, 리체스 오프닝 표(resources/openings)
```

Shared code: `shared/` (`config/`, `exception/`, `id/` Snowflake ID, `domain/`)

## Architecture Principles

1. **Reactive-first**: WebFlux + Coroutines, non-blocking I/O. 오래 걸리는 작업(가져오기·분석)은 `Flow<ServerSentEvent>` 스트리밍
2. **Hexagonal dependency rule**: Domain has zero external deps (`domain-deps-check` 훅이 강제)
3. **Concurrency**: `@Version` 낙관적 락은 쓰지 않는다. 동시 갱신은 단일 쿼리 원자 처리(`ON CONFLICT ... DO UPDATE/NOTHING`)로, 여러 쓰기를 묶을 때만 `@Transactional`
4. **Immutable entities**: `data class` + `val`, state change via `copy()`
5. **IDs**: DB 시퀀스 대신 Snowflake(`shared/id/SnowflakeIdGenerator`)
6. **Persistence**: 읽기·쓰기 모두 jOOQ DSL + R2DBC `DatabaseClient`. Spring Data 엔티티는 새로 만들지 않는다(`games`에 남은 Repository는 jOOQ로 전환 예정)

## Key Commands

```bash
# Infra
docker compose up -d postgres            # DB만 (모니터링 스택: docker compose --profile monitoring up -d + bootRun --args='--spring.profiles.active=monitoring')

# Backend (:8081)
./gradlew bootRun
./gradlew test                           # 특정 테스트: ./gradlew test --tests "org.raonpark.chessriend.game.application.FolderServiceTest" (Kotest는 와일드카드를 무시하고 전부 돈다)
./gradlew flywayMigrate generateJooq     # 마이그레이션 적용 → jOOQ 코드 재생성

# Frontend (:5173, /api → :8081 프록시)
cd frontend && pnpm install
cd frontend && pnpm dev
cd frontend && pnpm test                 # watch / 1회 실행: pnpm test:run
cd frontend && pnpm lint
cd frontend && pnpm build                # tsc -b && vite build
```

## Mac / Windows

같은 저장소를 macOS와 Windows에서 번갈아 쓴다. **맥 전용 경로·명령은 Windows에 맞춰 고치지 않는다. Windows용은 따로 둔다.**

- **그대로 두는 맥 전용 항목**: `.claude/hooks/*.sh`(`/usr/bin/python3`·`osascript`), `settings.local.json`의 `serena`(`/Users/raonpark/...`), `application.yml`의 Stockfish 기본 경로(`/opt/homebrew/bin/stockfish`), `netty-resolver-dns-native-macos`
- **훅**: `settings.local.json`의 훅은 모두 `.claude/hooks/run-hook.sh <이름>`을 거친다. Windows(Git Bash)면 `.claude/hooks/windows/<이름>.sh`, 그 밖에는 기존 `.claude/hooks/<이름>.sh`를 실행한다. 훅을 고치거나 추가하면 **두 판을 함께** 맞춘다.
  - Windows 판은 도구가 없으면 검사를 말없이 건너뛴다. python이 없으면 대부분의 훅, `frontend/node_modules`가 없으면(`pnpm install` 전) `eslint-check`·`tsc-check`. 훅이 조용하다고 통과했다는 뜻은 아니다
- **셸**: Bash 툴은 Git Bash(`./gradlew`), PowerShell에서는 `.\gradlew.bat`. 셸 스크립트는 LF(`.gitattributes`의 `*.sh text eol=lf`)
- **Windows에서 엔진 분석**: `.env`(또는 환경변수)에 `CHESS_ENGINE_PATH=<stockfish.exe 경로>`. 실엔진 테스트(`RealEngineAnalysisTest`)는 `RUN_ENGINE_TEST` + `CHESS_ENGINE_PATH` 환경변수가 있어야 돈다
- **postgres MCP**: `.mcp.json`이 `POSTGRES_HOST/PORT/DB/USER/PASSWORD` 환경변수를 읽는다(`.env`가 아니라 Claude Code를 띄운 셸의 환경변수)

## Development Checklist

새 기능은 `/feature-flow <기능 설명>`으로 시작하면 시안 → 계약 → 구현 → 검증(`/verify`) → 마무리(`/patch-note`) 순서로 진행한다(`docs/dev-workflow.md`).
버그 수정은 `/bugfix <증상>`: 재현 → 고치기 전에 실패하는 테스트 → 최소 수정 → `/verify` → 작업내역.

각 도메인 기능 개발 시:
- [ ] Domain (엔티티, 값 객체)
- [ ] Port out (Repository, Client 인터페이스)
- [ ] Port in (UseCase 인터페이스)
- [ ] Application (UseCase 구현 — 여러 쓰기를 묶을 때만 `@Transactional`)
- [ ] Flyway 마이그레이션 `V{다음번호}__*.sql` (병합된 파일은 수정 금지) → `./gradlew flywayMigrate generateJooq`
- [ ] Adapter out/persistence (jOOQ DSL + DatabaseClient — `database.md`)
- [ ] Adapter out/client · engine · chess (외부 API / Stockfish / chesslib가 필요할 때만)
- [ ] Adapter in/web (Controller, `suspend` 함수, 스트리밍은 `Flow<ServerSentEvent>`)
- [ ] DTO (Request/Response)
- [ ] 백엔드 enum·분류 값을 API로 내보내거나 바꿨다면 프론트 대응 타입도 (`be-fe-sync.md`)
- [ ] Exception (`shared/exception/`에 추가 + `GlobalExceptionHandler` 매핑)
- [ ] Test (`testing.md` — 단위는 `DescribeSpec` + MockK, `@SpringBootTest`는 `DescribeSpec` + Spring 확장 + Testcontainers)
- [ ] `application.yml` 설정 추가
- [ ] 패키지 README·`src/README.md`(API 표)·`frontend/README.md` 갱신, 사용법이 바뀌면 `docs/guide.md`
- [ ] `docs/work-logs/{영역}/` 작업 내역 문서 (`docs.md`)

## Code Conventions

- 한국어 주석 허용, 코드(변수명, 함수명, 클래스명)는 영어
- 모든 비즈니스 로직은 테스트 필수
- Detailed conventions: `.claude/rules/` (loaded per file type)
- 그 밖의 기준 문서: `src/README.md`(백엔드 구조·API 목록), `frontend/CONVENTIONS.md`, `frontend/DESIGN_SYSTEM.md`, `frontend/TESTING.md`, 패키지별 `README.md`

## Domain Glossary

- **PGN**: Portable Game Notation — 체스 기보 표준 포맷
- **FEN**: Forsyth-Edwards Notation — 체스 보드 상태 표현
- **UCI**: Universal Chess Interface — 체스 엔진 통신 프로토콜
- **Evaluation**: 엔진이 판단한 포지션 점수 (centipawn 단위). 분류는 cp를 승률(Win%)로 바꾼 뒤 손실로 판단
- **Move classification**: 엔진 자동 분류 Brilliant(!!) / Only move(!) / Blunder(??) / Mistake(?) / Inaccuracy(?!). Interesting(!?)은 사용자가 직접 표시
- **MultiPV**: 엔진이 최선 후보 여러 개를 함께 계산 — Only move 판정에 2개 사용
- **SEE**: Static Exchange Evaluation — 탁월수의 기물 희생 판정에 쓰는 교환 계산
- **Puzzle / Theme**: 분석한 내 게임에서 상대 실수 직후 장면으로 만든 전술 퍼즐. 테마는 포크·핀 등 18종(`docs/puzzle-themes.md`)
- **VisitorId**: 브라우저가 만든 익명 UUID. 인증이 아니라 방문자별 기록(푼 퍼즐)·분석 한도 구분용. 아직 로그인한 사용자와 이어져 있지 않다
- **Annotation / GameNote**: 수별 메모·화살표·변형선·!? 표시 / 게임 전체 메모·애칭
