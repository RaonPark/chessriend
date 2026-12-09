# Chessriend 경량 기능 개발 워크플로우

> 단일 서비스(Spring WebFlux + React + PostgreSQL) 규모에 맞춰, 빠르게 반복하되 계약·컨벤션·품질은 놓치지 않는 기능 개발 순서다.
> 이 문서는 **왜 이렇게 나눴는지와 어디에 구현돼 있는지**만 적는다. 단계별 절차는 스킬, 세부 기준은 규칙 파일, 기계적 검사는 훅이 정본이다. 같은 내용을 여기에 다시 적지 않는다.
> 시작: `/feature-flow <만들 기능 한 줄 설명>`. 새 화면·API·테이블이 생기는 요청이면 Claude가 이 스킬을 알아서 고른다.

---

## 설계 원칙

1. **변경 범위만 검증한다**: 로컬에서는 바뀐 기능의 테스트만 돌린다. 전체 회귀는 PR마다 CI(`.github/workflows/ci.yml`)가 돌린다. 백엔드 전체 테스트, 프론트 `test:run`·`build`가 여기에 들어 있다.
2. **기계적 규칙은 훅, 설계 판단은 사람**: 컨벤션·의존 방향·마이그레이션·테스트 스타일·린트·타입은 훅이 막고, 시안과 PR 같은 결정 지점에만 사람 게이트를 둔다. `/feature-flow`를 훅으로 강제하지 않는 것도 같은 이유다. 훅은 지금 하는 일이 새 기능인지 작은 수정인지 모른다. 그래서 스킬 설명으로 쓸 때를 정해 두고, 훅은 커밋 시점에 작업내역이 있는지만 본다. 단, Windows 판 훅은 필요한 도구가 없으면 검사를 건너뛴다(`CLAUDE.md` Mac / Windows 절).
3. **계약과 엣지 케이스를 앞으로 당긴다**: DB·API·BE↔FE 값 계약을 구현 전에 작업내역의 표로 정하고, 엣지 케이스는 Playwright보다 빠른 유닛·통합 테스트에서 먼저 잡는다. 계약을 코드가 아니라 표로 두는 이유는, 응답 DTO가 `from(domain)`으로 도메인 클래스를 써서 도메인보다 먼저 완성할 수 없기 때문이다.
4. **문서는 상시와 조건부를 나눈다**: 작업내역은 매번, 패치 노트는 사용자가 체감하는 변화가 있을 때만, 아키텍처 문서·README는 해당 내용이 바뀌었을 때만 쓴다. 의사결정 기록은 작업내역의 의사결정 표, 운영 가이드는 `src/README.md`와 `CLAUDE.md` Mac / Windows 절로 대신한다(`docs/adr/`·`docs/ops/`는 만들지 않는다).

---

## 전체 흐름

```text
[Phase 1. 시안]   docs/mockups/ 정적 HTML (새 화면·패널을 만들 때만)
                     └─ ✋ 게이트 1: 시안 결정

[Phase 2. 계약]   둘 곳 결정 → DB·API·BE↔FE 값 계약을 작업내역에 표로
                     └─ ✋ 둘 곳이 애매하거나 스키마·API 변경이 클 때만 확인

[Phase 3. 구현]   Spring + React + 테스트(정상 + 엣지 케이스)
                     └─ ⚙️ 훅이 편집할 때마다 막는다

[Phase 4. 검증]   타깃 테스트 → 실서버 Playwright 핵심 흐름 → 체크리스트 자가 리뷰 1회

[Phase 5. 마무리] 작업내역 + README 갱신 + (조건부) 패치 노트·아키텍처 문서
                     └─ ⚙️ 작업내역 없이 커밋하면 훅이 확인을 받는다
                     └─ ✋ 게이트 2: 최종 확인 후 PR
```

---

## 어디에 구현돼 있나

| 단계 | 스킬 | 규칙 | 훅 |
|---|---|---|---|
| 전체 | `/feature-flow` (직접 부르거나, 새 화면·API·테이블이 생기는 요청이면 Claude가 고른다) | | `worklog-check` (기능 브랜치에서 작업내역 없이 커밋하면 확인) |
| 1. 시안 | `/mockup` | `ui.md` | |
| 2. 계약 | `/feature-flow` 안에서 | `architecture.md`, `database.md`, `be-fe-sync.md`, `docs.md` | |
| 3. 구현 | `/feature-flow` 안에서 | `kotlin.md`, `spring.md`, `react.md`, `testing.md` 등 파일별 규칙 | `domain-deps-check`, `kotlin-conventions`, `flyway-guard`, `test-style-guard`, `eslint-check`, `tsc-check` |
| 4. 검증 | `/verify` | `testing.md`, `playwright.md` | |
| 5. 마무리 | `/patch-note` | `docs.md`, `patch-notes.md`, `glossary.md` | |

스킬은 `.claude/skills/<이름>/SKILL.md`, 규칙은 `.claude/rules/`, 훅은 `.claude/hooks/`(등록은 `.claude/settings.local.json`)에 있다. 슬래시 명령은 따로 두지 않는다. Claude Code에서 `.claude/commands/`는 스킬로 합쳐졌고, 스킬도 `/이름`으로 부른다.

### 남은 후보

| 종류 | 후보 | 만들지 않은 이유 / 조건 |
|---|---|---|
| CI | `ci.yml`에 `pnpm lint` 단계 | 지금 코드가 lint를 통과하는지 먼저 봐야 한다. 그 전까지는 `/verify`가 프론트를 고친 작업에서 `pnpm lint`를 한 번 돌린다 |
| Hook | `readme-check` 등록 | 이 훅은 README 파일이 **있는지**만 본다. 지금은 README가 모두 있어서 등록해도 걸리는 경우가 거의 없고, `game/`·`shared/`만 보므로 새 최상위 컨텍스트도 놓친다. README 갱신은 `/feature-flow` 5단계에서 챙긴다 |
| Hook | 컨텍스트 간 import 금지 | `code-structure-rules.md`의 검토 포인트. 업적 컨텍스트를 만들 때 정한다 |

---

## 의도적으로 하지 않는 것 (경량 유지선)

- 로컬에서 기능마다 전체 테스트를 반복 실행 (전체 회귀는 PR마다 CI가 돌린다)
- 서브에이전트 기반 다중 리뷰 라운드, 강제 감사 증거 체인
- 수동 OpenAPI YAML 작성·동기화 (실제 DTO와 TS 타입이 계약의 정본)
- 사소한 변경에 패치 노트·의사결정 기록·운영 가이드 의무 작성
- 시안 HTML에 실제 비즈니스 로직·복잡한 상태 구현
- 이 문서나 스킬에 규칙 파일의 세부 내용을 다시 적기 (링크만 건다)
