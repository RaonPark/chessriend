---
paths:
  - "docs/playwright-scenarios.md"
  - "frontend/**/*.tsx"
---

# Playwright 검사 규칙

브라우저로 직접 시나리오를 돌려야 할 때 (UI 회귀 확인, 통합 흐름 검증, 스크린샷 캡처) 적용한다.

## 언제 Playwright를 쓰는가

- 프론트엔드 변경 후 "실제로 동작하는지" 시각 확인이 필요할 때
- 백엔드 + 프론트 통합 흐름 (PGN 가져오기 → 분석 → 메모)
- 회귀 의심: 특정 수 네비게이션, 실시간 평가(수를 빠르게 넘길 때), 저장 후 새로고침 유지 등

타입 체크/유닛 테스트로 충분한 경우는 쓰지 않는다.

## 사전 조건

1. **백엔드 실행**: `./gradlew bootRun` (포트 8081 — `application.yml` 기준)
2. **DB 컨테이너 실행**: `docker compose up -d postgres`
3. **프론트엔드 실행**: `cd frontend && pnpm dev` (포트 5173)
4. **시작 URL**: `http://localhost:5173`
5. **로그인**: `/`(첫 화면)·`/login`·`/signup`·`/forgot-password`·`/reset-password`·`/patch-notes` 말고는 로그인해야 열린다. 구글 로그인은 자동화하지 않는다. 사용자에게 브라우저에서 로그인해 달라고 하거나, 버릴 수 있는 DB(`docker run --rm postgres:17`, 다른 포트)와 테스트용 메일함(`docker run --rm -p 1026:1025 -p 8026:8025 axllent/mailpit`)으로 서버를 따로 띄우고 이메일로 가입한다
   - 서버: `MAIL_HOST=localhost MAIL_PORT=1026 MAIL_FROM=chess@example.com` + `bootRun --args='--spring.mail.properties[mail.smtp.auth]=false --spring.mail.properties[mail.smtp.starttls.enable]=false --spring.mail.properties[mail.smtp.starttls.required]=false'`. `MAIL_HOST`를 빠뜨리면 실제 Gmail로 나간다
   - 코드: `http://localhost:8026/api/v1/search?query=to:<이메일>`의 메일 제목에 있다. 같은 이메일은 60초에 1통, 같은 IP에서 같은 이메일은 1시간에 5통, 같은 IP는 1시간에 20통. 코드 확인은 같은 IP에서 같은 이메일로 하루 10번
   - 삭제·가져오기처럼 데이터를 바꾸는 확인도 버릴 수 있는 DB에서 한다. 실제 개발 DB에 `DELETE /api/games/all` 같은 요청을 보내 접근 규칙을 시험하지 않는다

위 1~3 중 하나라도 안 떠 있으면 시나리오 실행 전에 띄우거나 사용자에게 확인.

## 시나리오 프롬프트 골격

`docs/playwright-scenarios.md`에 시나리오별 프롬프트가 있다. 새 시나리오 작성 시 다음 8개 섹션을 채운다:

1. **목표** — 한 줄
2. **시작 상태** — URL / 로그인 필요 여부 / 사전 데이터
3. **입력** — 구체적 값 (PGN, 유저명 등)
4. **순서** — 멀티스텝 분기가 있을 때만 (1, 2, 3...)
5. **성공 조건** — 어떤 요소/텍스트/URL이 보이면 OK
6. **실패 신호** — 에러 토스트, 빈 화면, 콘솔 에러
7. **회피** — 누르지 말 것 (외부 결제, 삭제 등 — 현 앱엔 거의 없음)
8. **보고** — 스크린샷 / 콘솔 로그 / 네트워크 요청 중 필요한 것

## 진행 방식

1. 시나리오 선택 후 `browser_navigate`로 시작 URL 진입
2. `browser_snapshot`으로 접근성 트리 확인 후 다음 동작 결정
3. 단계마다 **성공 조건**과 대조 — 일치하지 않으면 멈추고 보고
4. 실패 시: 스크린샷 + 콘솔 메시지(`browser_console_messages`) + 네트워크(`browser_network_requests`) 캡처
5. 종료 시 `browser_close`로 정리

## 보고 형식

각 시나리오 종료 후 다음을 사용자에게 전달:

- **결과**: PASS / FAIL / BLOCKED
- **실패 위치**: 어느 단계에서 어떤 조건이 안 맞았는지
- **증거**: 스크린샷 경로 (`docs/test-screenshots/` 하위), 핵심 콘솔/네트워크 로그
- **추정 원인**: 한 줄

## 알려진 UI / API 사실 (시나리오 문구와 불일치할 수 있음)

시나리오 프롬프트가 다른 값을 명시해도 아래는 **현 구현 기준**으로 진행한다. 시나리오 문구를 곧이곧대로 따르려다 막히면 멈추고 사용자에게 확인.

- **가져올 경기 수 옵션**: `/import` 페이지에는 **10 / 50 / 100 / 200** 4가지 버튼만 존재. 그 외 숫자(예: "5게임")가 시나리오에 적혀 있으면 **가장 가까운 옵션(보통 10)** 으로 진행하고 보고서에 명시.
- **PGN 가져오기 API**: `GET /api/games/import?source={LICHESS|CHESS_COM}&username={name}&max={n}` (선택: `since`·`until`·`timeCategory`·`rated`·`color`·`vs`) — `POST`가 아니라 **GET + 쿼리스트링**이고 응답은 **SSE(`text/event-stream`)**. 브라우저는 EventSource로 받으므로 진행 중에는 응답이 끝나지 않는다. 네트워크 필터링 시 메서드·완료 시점 가정 주의.
- **가져오기 상태·쿨다운**: `since`·`until` 없이 가져오면 플랫폼의 **최신 `max`판만 확인해 없는 것만** 저장한다(다 있으면 0개가 정상). 기간을 고르면 그 기간의 없는 게임을 `max`판 저장한다. 진행 목록은 언제나 최신 게임부터 쌓인다. 최신 `max`판이 모두 새 게임이고 전에 가져온 게임까지 닿지 않으면 끝난 뒤 「…사이에 게임이 더 있을 수도 있습니다…」가 나온다. 가져오기가 성공하면 같은 플랫폼·닉네임(대소문자 무시)은 **60초 동안 막힌다** — 화면은 **가져오기 시작**이 꺼지고 「N초 뒤에 다시 가져올 수 있습니다.」, API는 429 + `Retry-After`. 같은 닉네임으로 두 번 가져오는 시나리오는 60초를 기다리거나 다른 닉네임을 쓴다. 상태: `GET /api/games/import/status?source=&username=` → `{latestGameAt, cooldownRemainingSeconds}`
- **엔진 일괄 분석 API**: `GET /api/games/{gameId}/analysis/run?visitorId={UUID}` — 이것도 SSE이고 저장까지 서버가 한다(따로 저장하는 API 없음). 이미 분석한 게임은 바로 `complete`만 온다.
- **분석 한도**: 방문자당 동시 1건, IP당 동시 2건(하루 횟수 제한은 없다). 막히면 **게임 분석**이 꺼지고 「다른 게임을 분석하고 있습니다.」, API는 429 + `Retry-After`. 상태: `GET /api/games/{gameId}/analysis/run/status`(헤더 `X-Visitor-Id`) → `{blockedBy}`
- **화면 경로**: `/`(로그인 전 첫 화면, 로그인했으면 `/games`로) · `/login` · `/signup`(가입 → 코드 입력) · `/forgot-password` · `/reset-password#token=…` · `/games`(목록) · `/games/:id`(복기, `?move=N`이면 그 수에서 열림, `&line=uci,uci`가 붙으면 그 장면에 저장 전 변형선 + 「변형선 저장」 버튼 — 퍼즐 → 경기 보러 가기) · `/puzzles`(퍼즐 — 「전술 | 내 실수」 탭. 좁은 화면에선 왼쪽 메뉴 안 세그먼트가 숨어 있어 `button:has-text("내 실수"):visible`로 누른다) · `/import` · `/patch-notes`(패치 노트 — 주소에 버전이 없고 화면 안에서 고른다)
- **패치 노트 API**: `GET /api/patch-notes`(목록, 본문 없음) · `GET /api/patch-notes/{version}`(본문 `content` 포함, 없는 버전 404, `1.2`처럼 틀린 모양 400).
- **보드에서 수 두기**(퍼즐·복기): react-chessboard는 `locator.dragTo`가 먹지 않는다. 출발 칸 → 도착 칸을 차례로 클릭한다(`[data-square="g5"]` → `[data-square="f7"]`). 프로모션이면 이어서 기물 버튼(**퀸**·**나이트**·**룩**·**비숍**)을 눌러야 수가 두어진다
- **퍼즐이 없는 개발 DB**: 퍼즐은 분석 저장 뒤 네이티브 Stockfish로 만들어진다(Windows는 `CHESS_ENGINE_PATH` 필요). 화면만 볼 때는 DB에 행을 넣지 말고 `browser_run_code_unsafe`의 `page.route('**/api/puzzles/**', …)`로 `/random`·`/themes`·`/mistake-counts` 응답을 흉내 내고 `/attempts`는 204로 막는다. 내 실수 퍼즐은 깊이 30이라 실서버에서 첫 게임 퍼즐이 생기기까지 몇 분 걸린다
- **퍼즐 풀이 기록**은 방문자별이다: 요청 헤더 `X-Visitor-Id`(브라우저 localStorage `chessriend-visitor-id`의 UUID). 새 브라우저 컨텍스트에서는 "푼 퍼즐"이 비어 있는 게 정상.
