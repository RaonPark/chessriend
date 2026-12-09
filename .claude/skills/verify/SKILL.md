---
name: verify
description: 바뀐 기능만 골라 검증한다. 타깃 테스트, 실서버 Playwright 핵심 흐름, PR 전 체크리스트 자가 리뷰를 차례로 한다. 기능 구현을 마친 뒤나 PR을 만들기 직전에 쓴다.
argument-hint: "[기능 이름 또는 생략]"
---

# 변경 범위 검증

전체 회귀는 PR마다 CI(`.github/workflows/ci.yml`)가 돌린다. 백엔드 전체 테스트, 프론트 `test:run`·`build`가 들어 있다. 여기서는 바뀐 것만 본다.

## 1. 범위 파악

- `git status`와 `git diff --name-only main...HEAD`로 바뀐 파일을 모은다
- 백엔드에서 바뀐 클래스와 그 테스트 클래스, 프론트에서 바뀐 `src/features/<feature>`를 목록으로 만든다

## 2. 타깃 테스트

- 백엔드: `./gradlew test --tests "<클래스 전체 이름>"`. 테스트 클래스마다 `--tests`를 하나씩 붙인다. Kotest 스펙은 와일드카드를 주면 거르지 않고 전부 돈다(`.claude/rules/testing.md`)
- 프론트: `cd frontend && pnpm test:run src/features/<feature>`. 타입 검사는 `tsc-check` 훅이 턴이 끝날 때마다 돌린다
- 프론트를 고쳤으면 `cd frontend && pnpm lint`도 한 번 돌린다. CI에 lint 단계가 없고, `eslint-check` 훅은 편집한 파일만 본다
- 엣지 케이스(경계값, 잘못된 입력, 예외 코드, null)를 다루는 테스트가 있는지 본다. 없으면 이 단계에서 더한다

## 3. 실서버 Playwright — 화면이나 API가 바뀌었을 때만

- 서버를 띄운다: `docker compose up -d postgres` → `./gradlew bootRun`(:8081) → `cd frontend && pnpm dev`(:5173)
- 이번 기능의 핵심 흐름과 관련 스모크 1~2개만 돌린다. 시나리오, API 형태, 주의점은 `.claude/rules/playwright.md`
- 확인할 것: 응답 필드와 null, 새로고침한 뒤에도 DB에 남는지. 가져오기와 분석은 SSE(EventSource)라서 진행 중에는 요청이 끝나지 않는다. 개발 환경은 Vite 프록시를 거쳐 출처가 같으므로 CORS는 보지 않는다
- 통과 기준: 기대한 화면이 나오고, 콘솔 에러와 의도하지 않은 4xx/5xx가 0건

## 4. 체크리스트 자가 리뷰 — 한 번

실제 결함이나 문서 불일치가 있을 때만 고친다.

- [ ] **성능**: 루프 안에서 DB 조회·외부 API 호출을 하지 않는다(N+1). 다건 처리를 단건 엔드포인트 루프로 하지 않고 일괄 엔드포인트 한 번으로 처리한다
- [ ] **트랜잭션·코루틴**: 트랜잭션 범위가 너무 넓지 않은지, `CancellationException`을 삼키지 않는지, 블로킹 호출이 없는지
- [ ] **React 렌더링**: Zustand store 전체 구독, 불필요한 `useEffect`·재렌더가 없는지
- [ ] **보안·시크릿**: 하드코딩한 키·토큰, 로그에 남는 민감정보, 내부 정보가 드러나는 예외 메시지가 없는지
- [ ] **예외**: `shared/exception/`의 커스텀 예외를 쓰고 `GlobalExceptionHandler`에 매핑했는지(`.claude/rules/spring.md`)
- [ ] **BE↔FE 계약**: 백엔드 enum·분류 값을 API로 내보내거나 바꿨으면 프론트 대응 타입도 바꿨는지(`.claude/rules/be-fe-sync.md`)
- [ ] **`.claude/` 신선도**: 이번 변경으로 `CLAUDE.md`, `.claude/rules/`, `.claude/hooks/`, `.claude/skills/`에 사실과 달라진 곳이 생겼는지. 이번 diff에 관련된 항목만 본다
  - 예: 새 커스텀 예외 → `spring.md` 예외 표 / 새 공용 컴포넌트 → `ui.md` / API·화면 옵션 변경 → `playwright.md`

## 5. 보고

무엇을 돌렸고 결과가 어땠는지 표로 보여 준다. 실패는 출력 그대로 붙인다. 건너뛴 단계는 이유를 적는다.

| 단계 | 돌린 것 | 결과 |
|---|---|---|
