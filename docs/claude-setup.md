# Claude Code 설정

이 저장소의 Claude Code 스킬·규칙·훅·MCP 구성을 모아 둔 문서다. 개발 흐름을 왜 이렇게 나눴는지는 [`docs/dev-workflow.md`](dev-workflow.md)에 있다.

| 위치 | 내용 |
|------|------|
| [`CLAUDE.md`](../CLAUDE.md) | 기술 스택, 헥사고날 규칙, 기능 개발 체크리스트, macOS·Windows 차이 |
| [`.claude/rules/`](../.claude/rules/) | 파일 종류별로 자동으로 읽히는 규칙 (frontmatter `paths`) |
| [`.claude/skills/`](../.claude/skills/) | 기능 개발·버그 수정 단계별 스킬 |
| [`.claude/hooks/`](../.claude/hooks/) | 편집·명령·커밋 때 도는 검사 (등록: `.claude/settings.local.json`) |

## 스킬

| 스킬 | 쓰는 때 |
|------|---------|
| `/feature-flow` | 새 화면·API·테이블이 생기는 기능 (시안 → 계약 → 구현 → 검증 → 마무리) |
| `/bugfix` | 버그 수정 (재현 → 실패하는 테스트 → 최소 수정 → `/verify` → 작업내역) |
| `/mockup` | 새 화면이나 패널의 정적 HTML 시안 (`docs/mockups/`) |
| `/verify` | 바뀐 기능 테스트, 실서버 Playwright 확인, PR 전 체크리스트 |
| `/patch-note` | 사용자가 체감하는 변화를 패치 노트로 작성 (`docs/patch-notes/`) |
| `/new-domain` | 새 바운디드 컨텍스트 스캐폴드 |
| `/feature-checklist` | 백엔드 기능의 빠진 레이어·테스트·문서 점검 (`CLAUDE.md` 체크리스트 기준) |

## 규칙

| 파일 | 다루는 것 |
|------|-----------|
| `kotlin.md` | 널 안전, 코루틴, 로깅, 상수 위치, enum과 sealed 선택 |
| `spring.md` | WebFlux, DI, 예외 |
| `database.md` | jOOQ + R2DBC |
| `architecture.md` | 새 기능을 둘 곳, 컨텍스트 간 참조, UseCase, DTO |
| `testing.md` | 백엔드·프론트엔드 테스트 |
| `be-fe-sync.md` | 백엔드와 프론트엔드가 함께 바꿔야 하는 값 |
| `react.md` | 상태, 타입, feature 경계 |
| `ui.md` | 네이티브 UI 금지, 디자인 토큰 |
| `ui-text.md` | 화면 문구 문체(합니다체)와 표기 |
| `playwright.md` | 브라우저 시나리오 |
| `docs.md` | 작업내역 위치·내용, README 작성 기준 |
| `patch-notes.md` | 패치 노트 양식, 예시, 용어집 |
| `glossary.md` | 사용자가 읽는 글에 새 표기를 쓸 때 용어집에 더할지 사용자에게 묻는 법 |

## 훅

모든 훅은 `run-hook.sh <이름>`을 거쳐 OS별로 갈린다. macOS는 `.claude/hooks/<이름>.sh`, Windows(Git Bash)는 `.claude/hooks/windows/<이름>.sh`를 실행한다. 훅을 고치면 두 판을 함께 맞춘다. Windows 판은 python이나 `frontend/node_modules`가 없으면 검사를 건너뛴다.

| 훅 | 이벤트 | 하는 일 |
|----|--------|---------|
| `bash-guard` | PreToolUse(Bash) | 재귀 삭제, force push, `.env` 읽기 같은 위험한 명령 차단·확인 |
| `worklog-check` | PreToolUse(Bash) | 기능 브랜치에서 작업내역 없이 커밋하면 확인 |
| `flyway-guard` | Pre·PostToolUse(Edit·Write) | 병합된 마이그레이션 수정 차단, 수정 후 `generateJooq` 안내 |
| `test-style-guard` | PreToolUse(Edit·Write) | 백엔드 테스트에 JUnit `@Test` 신규 유입 차단 |
| `domain-deps-check` | PostToolUse | `domain/`의 Spring·jOOQ·R2DBC import 경고 |
| `kotlin-conventions` | PostToolUse | `.block()`, `GlobalScope`, `@Autowired` 필드 주입, `!!`, `ResponseEntity` 등 차단 |
| `eslint-check` | PostToolUse | 편집한 프론트엔드 파일 ESLint 실행 |
| `tsc-check` | Stop | 턴 종료 시 프론트엔드 타입 검사 1회 실행 |
| `notify` | Notification·Stop | 데스크톱 알림 (macOS `osascript`, Windows 토스트) |
| `readme-check` | 등록 안 함 | 패키지 README 누락 경고 (등록 방법은 아래) |

`readme-check`를 쓰려면 `.claude/settings.local.json`의 `PostToolUse`(matcher `Edit|Write`)에 다음을 더한다. 막지 않고 경고만 한다.

```json
{ "type": "command", "command": "bash \"${CLAUDE_PROJECT_DIR}/.claude/hooks/run-hook.sh\" readme-check", "timeout": 10 }
```

## MCP 서버

- `postgres`(`.mcp.json`): 로컬 DB 조회. Claude Code를 띄운 셸에 `POSTGRES_*` 환경 변수가 있어야 한다.
- `playwright`: 브라우저 확인. 저장소가 아니라 각자의 `~/.claude.json`에 등록한다.

`settings.json`·`settings.local.json`의 `mcpServers` 키는 읽히지 않는다. 서버를 더할 때는 `.mcp.json`이나 `claude mcp add`를 쓰고 `claude mcp list`로 확인한다.
