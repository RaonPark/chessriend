# 문서 가독성 정리 — AI가 읽는 문서를 짧고 정확하게

작업일: 2026-12-21 · 브랜치: `chore/docs-readability-cleanup`

## 요청

- 문서 가독성 진단 보고서를 실제 작업 맥락에 맞춰 검토하고 정리한다.
- "AI가 작업에 쓰는 md를 손상시키고 싶지는 않지만, 방대하고 불필요한 컨텍스트로 혼동을 주고 싶지도 않다."

## What

- **패키지·프론트 README 압축**: `frontend/README.md`, `game/{adapter,application,domain,port}/README.md`. 표의 설명은 역할 한 줄로 두고, 세부 동작은 코드(KDoc/TSDoc)·테스트에 맡긴다. 어기면 버그가 나는 제약만 「변경 시 주의사항」에 남겼다. 이 작성 기준은 `.claude/rules/docs.md`에 더했다.
- **Claude 설정 분리**: `src/README.md`에 있던 스킬·규칙·훅·MCP 설명을 `docs/claude-setup.md`로 옮겼다.
- **패치 노트 규칙**(`TEMPLATE.md`, `patch-note` 스킬, `be-fe-sync.md`, `patch-notes.md`)
  - 판정·분류·퍼즐 조건 변경은 무엇이 바뀌었는지 한 줄만 쓴다. 기준 설명과 적용 범위(재분석 안내 포함)는 쓰지 않는다
  - 4문항 대신 짧은 초안을 먼저 보여 주고 덧붙일 말만 묻는다. 만든 이유는 큰 기능일 때만 묻는다
  - 하이라이트 표는 항목이 둘 이상일 때만 넣는다
- **스킬**
  - `new-domain`: Spring Data 엔티티·Repository 대신 jOOQ 어댑터를 만든다(파일 11개 → 9개). 작업내역 경로를 `docs/work-logs/`로 맞췄다
  - `feature-checklist`: 체크리스트 사본을 없애고 `CLAUDE.md`를 따른다
- **틀린 내용 수정**: `src/README.md`(오프닝 요약 API 설명), `docs/architecture.md`(없는 파일 안내, 깨진 인용문), `database.md`(jOOQ 어댑터 목록), `frontend/CONVENTIONS.md`(위반 목록·라우트), `docs/how-to-request.md`·`code-structure-rules.md`
- **백로그**: `docs/next_tasks.md`에서 끝난 작업을 완료 표로 옮겼다
- `docs/baeldung.md` 삭제

## Why

- README의 표 설명이 길고 구현이 바뀔 때마다 덧붙어, 필요한 제약이 묻혔다.
- 스킬 두 개가 `CLAUDE.md`와 반대로(Spring Data 사용) 지시하고 있었다.
- 패치 노트 규칙이 실제 결정과 달라 AI가 긴 초안과 적용 범위 안내를 반복해서 썼다.

## 확인

- 바뀐 md의 상대 링크·파일 경로·코드 블록 짝 확인
- 문서만 바꿔 테스트는 돌리지 않았다. `new-domain` 스킬로 실제 생성해 컴파일해 보지는 않았다

## 함께 머지할 순서

`frontend/README.md`·`architecture.md`·`next_tasks.md`는 복기 화면 개편(#46)의 컴포넌트와 설정을 가리킨다. **#46을 먼저 머지한다.**
