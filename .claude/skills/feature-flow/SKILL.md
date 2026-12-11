---
name: feature-flow
description: 새 기능을 시안 → 계약 → 구현 → 검증 → 마무리 5단계와 사람 게이트 2개로 진행한다. 새 화면, 새 API, 새 테이블이 생기는 기능 작업에 쓴다(예 "퍼즐 통계 화면 만들어줘"). 버그 수정(`/bugfix`), 문구·스타일 수정, 리팩터링, 테스트·문서·설정 작업에는 쓰지 않는다.
argument-hint: "<만들 기능 한 줄 설명>"
---

# 기능 개발 흐름

만들 기능: $ARGUMENTS

이 스킬에는 단계, 게이트, 순서만 있다. 세부 기준은 각 단계가 가리키는 규칙 파일과 스킬이 정본이다. 이렇게 나눈 이유는 `docs/dev-workflow.md`에 있다.

## 시작 전

- 범위가 백엔드, 프론트, 둘 다 중 어디인지 분명하지 않으면 묻는다.
- 브랜치를 정한다. 작업내역 파일 이름이 브랜치 이름에서 나온다(`.claude/rules/docs.md`). `main`이면 새 브랜치를 만들지 묻는다.
- Windows라면 `frontend/node_modules`가 있는지 본다. 없으면 ESLint·tsc 훅이 말없이 건너뛰므로, 프론트를 고칠 작업이면 `cd frontend && pnpm install`을 먼저 제안한다.
- 아래 5단계를 할 일 목록으로 만들고, 단계를 넘어갈 때마다 지금 어느 단계인지 한 줄로 알린다.

## Phase 1. 시안 — 새 화면이나 패널을 만들 때만

- `mockup` 스킬(`.claude/skills/mockup/SKILL.md`)을 따른다.
- 기존 화면의 버튼·문구·간격 수정, 백엔드만 바뀌는 작업, 버그 수정이면 건너뛰고 이유를 한 줄로 말한다.
- **✋ 게이트 1**: 사용자가 시안을 확정하기 전에는 Phase 2로 넘어가지 않는다.

## Phase 2. 계약 — 코드가 아니라 작업내역의 표

응답 DTO는 `from(domain)`으로 도메인 클래스를 쓰므로 도메인보다 먼저 완성할 수 없다. 이 단계에서는 정하기만 하고 코드는 Phase 3에서 쓴다.

1. **둘 곳**: `game/` 안의 하위 패키지인지, 최상위 컨텍스트인지 정한다(`.claude/rules/architecture.md`의 "새 기능을 둘 곳"). 애매하면 정하기 전에 묻는다.
2. **DB**: 새 테이블·컬럼·제약·인덱스(`.claude/rules/database.md`)
3. **API**: 엔드포인트(메서드·경로·쿼리·에러 코드), 요청·응답 필드와 null 허용 여부. 오래 걸리는 작업이면 SSE
4. **BE↔FE 값 계약**: 응답에 나가는 enum·분류 값·퍼즐 테마와 짝이 되는 프론트 타입(`.claude/rules/be-fe-sync.md`)

작업내역 파일을 만들고 "계약" 절에 표로 적는다.

```markdown
| 엔드포인트 | 요청 | 응답 (null 허용) | 에러 |
|---|---|---|---|
| `GET /api/puzzles?theme=` | theme: 선택 | `id`, `fen`, `theme`, `solvedAt?` | 404 `PuzzleNotFound` |
```

- **✋ 확인**: 둘 곳이 애매하거나, 새 테이블이 생기거나, 기존 API의 응답 모양이 바뀌면 표를 보여 주고 확인받는다. 그 밖에는 적고 넘어간다.

## Phase 3. 구현

- 백엔드는 `CLAUDE.md`의 Development Checklist 순서를 따른다(domain → port → application → 마이그레이션·`generateJooq` → adapter → DTO → 예외).
- 프론트는 API·Query Key → store(필요할 때) → 컴포넌트 순서다(`.claude/rules/react.md`, `frontend/CONVENTIONS.md`).
- 테스트는 구현과 함께 정상 경우와 엣지 케이스를 쓴다(`.claude/rules/testing.md`, `frontend/TESTING.md`).
- 훅이 막으면 우회하지 말고 그 규칙에 맞게 고친다.

## Phase 4. 검증

- `verify` 스킬(`.claude/skills/verify/SKILL.md`)을 따른다. 타깃 테스트, 실서버 Playwright, 체크리스트 자가 리뷰 순서다.
- 실패한 항목이 있으면 고치고 그 항목만 다시 돌린다.

## Phase 5. 마무리

1. **작업내역**을 마저 채운다. What / Why / 변경 파일과 의사결정 표(`.claude/rules/docs.md`)
2. **README**는 바뀐 것만 고친다. API 추가·변경 → `src/README.md`의 REST API 요약 표 / 패키지 구조·책임 → 그 패키지의 `README.md` / 화면·명령 → `frontend/README.md` / 사용자가 쓰는 법이 바뀌면 `docs/guide.md`(사용 가이드). 루트 `README.md`는 기능 목록에 한 줄 더할 때만 고친다
3. 사용자가 체감하는 변화가 있으면 **패치 노트**를 쓴다. `patch-note` 스킬(`.claude/skills/patch-note/SKILL.md`)
4. 새 컨텍스트나 레이어·외부 연동 구조가 바뀌었으면 `docs/architecture.md`
5. **✋ 게이트 2**: 변경 요약, 테스트 결과, 패치 노트(있으면)를 보여 준다. 커밋과 PR은 사용자가 요청할 때만 한다.
