# 로그인 1차 — 오픈페이지 · 구글 로그인 · JWT 쿠키

> 시안 확정: 2026-12-25 / 계약 확정: 2026-12-26

## 요청

- Spring Security로 로그인을 만든다. 수단은 구글(OIDC)과 이메일/비밀번호.
- 비로그인은 오픈페이지만 본다. 다른 기능을 누르면 로그인 페이지로 보낸다.
- 로그인 상태는 JWT를 쿠키에 담아 유지한다.

### PR 순서

| 차수 | 내용 |
|---|---|
| **1차 (이 문서)** | 오픈페이지, 로그인 페이지, 구글 로그인, JWT 쿠키, 로그아웃, 모든 기능에 로그인 요구 |
| 2차 | 이메일 가입(메일로 받은 6자리 코드), 비밀번호 로그인, 비밀번호 재설정(메일 링크), 닉네임 변경, 같은 이메일의 구글 계정과 연결 |
| 3차 | 게임·폴더·메모·퍼즐 기록을 사용자별로 분리, 방문자 ID 정리 |

**3차 전에는 공개 배포하지 않는다.** 로그인한 사람끼리는 모든 게임을 보고 지울 수 있다.

## 시안

- 오픈페이지: `docs/mockups/open-page-ui.html` B안(`#B`)
- 로그인 페이지: `docs/mockups/login-ui.html` A안(`#A-google`, `#A-failed`, `#A-account`)

## 조사

| 항목 | 결과 |
|---|---|
| 의존성 (Boot 4.0.5) | `spring-boot-starter-security-oauth2-client`, `spring-boot-starter-security-oauth2-resource-server`. Spring Security 7.0.4 |
| CSRF 함정 | `oauth2ResourceServer()`는 토큰이 있는 요청의 CSRF 검사를 자동으로 끈다(`ServerHttpSecurity.registerDefaultCsrfOverride`). 헤더로 보내는 토큰에는 맞지만 쿠키에서 토큰을 읽으면 검사가 통째로 꺼진다. `requireCsrfProtectionMatcher`를 직접 지정해야 한다 |
| SSE | 가져오기·분석은 `EventSource`라 헤더를 못 붙이고 401도 읽지 못한다. 연결 전에 토큰이 살아 있는지 확인해야 한다 |
| 구글 팝업 | Stockfish WASM 때문에 COOP가 `same-origin`이라 팝업 대신 페이지 이동으로 한다 |
| `apiFetch`를 안 거치는 호출 | `gameApi.ts`의 삭제 3개가 `fetch`를 직접 쓴다. CSRF 헤더와 토큰 재발급을 위해 `apiFetch`로 옮긴다 |
| 구글 설정이 없는 환경 | client-id가 비면 앱이 뜨지 않는다. CI·새 개발 환경을 위해 자리표시 값을 기본으로 둔다 |
| 기존 컨트롤러 테스트 5개 | 로그인 없이 호출하므로 모두 401이 된다. 테스트용 토큰을 붙이는 도우미가 필요하다 |

## 계약

### 둘 곳

최상위 컨텍스트 **`user/`** (`.claude/rules/architecture.md`에 예정된 이름). 자기 테이블과 화면이 있고 `game`은 이 기능을 몰라도 동작한다. 보안 필터 설정도 `user/adapter/in/security/`에 둔다. `shared/`는 컨텍스트를 import할 수 없기 때문이다.

### DB — `V13__create_users.sql`

| 테이블 | 컬럼 | 제약 |
|---|---|---|
| `users` | `id` BIGINT(Snowflake), `email` VARCHAR(254), `nickname` VARCHAR(50), `created_at`, `updated_at` | PK `id`, UNIQUE `email`(소문자로 저장) |
| `user_identities` | `provider` VARCHAR(20)(`GOOGLE`), `provider_user_id` VARCHAR(255)(구글 `sub`), `user_id`, `created_at` | PK `(provider, provider_user_id)`, UNIQUE `(user_id, provider)`, FK → `users` CASCADE |
| `login_sessions` | `id` BIGINT, `user_id`, `token_hash` VARCHAR(64)(SHA-256), `expires_at`, `created_at` | PK `id`, UNIQUE `token_hash`, 인덱스 `user_id`, FK → `users` CASCADE |

- 구글 계정은 이메일이 아니라 `sub`로 알아본다. 이메일은 바뀔 수 있다.
- 리프레시 토큰 원문은 저장하지 않는다. 만료된 행은 그 사용자가 다시 로그인할 때 지운다.

### API

| 엔드포인트 | 요청 | 응답 | 에러 |
|---|---|---|---|
| `GET /api/auth/oauth2/authorization/google` | — | 302 구글 | — |
| `GET /api/auth/oauth2/callback/google` | 구글이 붙이는 `code`, `state` | 302 `/` + 쿠키 | 302 `/login?error=google` |
| `GET /api/users/me` | — | `id`(문자열), `email`, `nickname` (모두 null 없음) | 401 |
| `POST /api/auth/refresh` | 리프레시 쿠키 | 204 + 새 액세스 쿠키 | 401 (쿠키도 지움) |
| `POST /api/auth/logout` | — | 204 + 쿠키 삭제, `login_sessions` 행 삭제 | — (이미 로그아웃이어도 204) |

401·403도 기존 `ErrorResponse` 모양으로 보낸다. 기존 API의 응답 모양은 바뀌지 않는다.

### 접근 규칙

| 경로 | 로그인 |
|---|---|
| `/api/auth/**`, `/api/patch-notes/**` | 필요 없음 |
| `/actuator/health`, `/actuator/prometheus` | 필요 없음 (Prometheus 수집) |
| 그 밖의 전부 (게임·폴더·퍼즐·분석·API 문서) | 필요 |

### 쿠키

| 쿠키 | 내용 | 수명 | 속성 |
|---|---|---|---|
| `access_token` | JWT(HS256, `sub` = 사용자 ID) | 15분 | HttpOnly, SameSite=Lax, Path=`/` |
| `refresh_token` | 무작위 256비트 | 30일, 쓸 때마다 연장 | HttpOnly, SameSite=Lax, Path=`/api/auth` |
| `XSRF-TOKEN` | CSRF 토큰 | 브라우저 세션 | 프론트가 읽어 `X-XSRF-TOKEN` 헤더로 보냄 |

`Secure`는 웹 주소가 `https`면 자동으로 켠다.

### 프론트

| 경로 | 비로그인 | 로그인 |
|---|---|---|
| `/` | 오픈페이지 | 가려던 화면, 없으면 `/games` |
| `/login` | 로그인 페이지 | `/`와 같음 |
| `/patch-notes` | 열림 | 열림 |
| `/games`, `/games/:id`, `/puzzles`, `/import` | `/login`으로 이동(가려던 주소 기억) | 열림 |

- `apiFetch`는 401을 받으면 재발급을 한 번 하고 다시 보낸다. 동시에 여러 요청이 401이어도 재발급은 한 번만 한다.
- 가려던 주소는 브라우저(`sessionStorage`)에만 두고 서버에 넘기지 않는다.

### BE↔FE 값

| 값 | 백엔드 | 프론트 | 화면 문구 |
|---|---|---|---|
| `/login?error=google` | 로그인 실패 처리 | 로그인 페이지 | 구글 로그인에 실패했습니다. 다시 시도해 주세요. |

`GOOGLE`(로그인 수단)은 응답에 내보내지 않는다.

### 설정 (환경변수)

| 이름 | 기본값 | 뜻 |
|---|---|---|
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | 자리표시 값 | 없으면 앱은 뜨고 구글 로그인만 실패한다 |
| `CHESSRIEND_WEB_BASE_URL` | `http://localhost:5173` | 구글 리디렉션 주소와 쿠키 `Secure`를 정한다 |
| `CHESSRIEND_JWT_SECRET` | 비면 시작할 때 무작위 | 서버를 다시 띄워도 재발급으로 이어져 로그아웃되지 않는다. 서버를 여러 대 띄우면 같은 값을 넣어야 한다 |

구글 콘솔에 넣을 리디렉션 URI: `http://localhost:5173/api/auth/oauth2/callback/google`

### 정한 이유

| 결정 | 이유 |
|---|---|
| 액세스 JWT 15분 + DB에 저장한 리프레시 토큰 | JWT만 쓰면 로그아웃해도 만료 전까지 살아 있다. 재발급 때 DB를 확인하므로 늦어도 15분 안에 끊긴다 |
| 리프레시 토큰을 매번 바꾸지 않음 | 탭 두 개가 동시에 재발급하면 먼저 온 쪽이 토큰을 바꿔 다른 탭이 로그아웃된다. 막으려면 유예 시간이 필요해 복잡해진다. HttpOnly 쿠키라 스크립트로 훔칠 수 없어 우선 단순하게 둔다 |
| 구글에 다녀오는 몇 분만 서버 메모리 세션 사용 | `state`·`nonce` 보관용이고 로그인 유지에는 쓰지 않는다. 서버를 여러 대 띄울 때 쿠키나 Redis로 옮긴다 |
| 이메일이 확인되지 않은 구글 계정은 거절 | 2차에서 같은 이메일의 계정을 연결할 때 남의 계정이 붙는 것을 막는다 |
| 같은 이메일에 다른 구글 `sub`가 오면 로그인 실패 | 주소가 다른 사람에게 다시 배정됐을 수 있어 자동으로 잇지 않는다 |

### 구현하면서 계약과 달라진 것

| 항목 | 계약 | 구현 | 이유 |
|---|---|---|---|
| `access_token` 쿠키 Path | `/api` | `/` | API 문서(`/swagger-ui.html`, `/v3/api-docs`)도 로그인해야 열리는데 `/api` 밖이라 쿠키가 가지 않는다 |
| JWT 검사 방식 | `oauth2ResourceServer()` + CSRF 직접 지정 | `ServerSecurityContextRepository`를 직접 둠(`AccessTokenContextRepository`) | CSRF 검사가 꺼지는 함정이 아예 없다. 만료된 토큰이 와도 공개 경로와 재발급이 401로 막히지 않는다. 의존성은 `oauth2-client` 하나로 충분하다 |

## 변경 내용

### 백엔드

- **`user/` 컨텍스트**: 구글 로그인, 재발급, 로그아웃, 내 정보. 구조와 주의사항은 `src/main/kotlin/org/raonpark/chessriend/user/README.md`
- **접근 규칙**: 공개 경로를 뺀 모든 API가 로그인을 요구한다. 401·403은 기존 `ErrorResponse` 모양
- **CSRF**: `XSRF-TOKEN` 쿠키 값을 `X-XSRF-TOKEN` 헤더로 보내야 한다. Swagger의 「Try it out」도 보내게 설정했다(`springdoc.swagger-ui.csrf.enabled`)
- **`.env`가 읽히지 않던 문제**: `spring-dotenv` 4.0.0은 Spring Boot 4에서 불리지 않는다(부트스트랩 컨텍스트 클래스의 패키지가 바뀜). `springboot4-dotenv` 5.1.0으로 바꿨다. 그동안 무시되던 `LICHESS_API_TOKEN`, `CHESS_ENGINE_PATH` 같은 값도 이제 적용된다

### 프론트엔드

| 파일 | 역할 |
|---|---|
| `shared/api/apiClient.ts` | CSRF 헤더, 401이면 재발급 한 번 뒤 다시 보내기(동시 요청은 재발급을 함께 기다린다), `ensureSession()` |
| `app/queryClient.ts` | 어느 요청이든 401로 끝나면 로그인 상태를 `null`로 바꾼다. 401은 다시 시도하지 않는다 |
| `app/router.tsx` | `/`(오픈페이지), `/login` 추가. 게임·퍼즐·가져오기는 `RequireAuth` 아래 |
| `app/Layout.tsx` | 비로그인은 「로그인」 버튼, 로그인하면 계정 메뉴. 확인 중에는 둘 다 띄우지 않는다. 메뉴 네 개는 늘 보인다 |
| `features/auth/` | `RequireAuth`(가려던 주소를 기억하고 `/login`으로), `GuestOnly`(이미 로그인했으면 가려던 화면으로), `LoginPage`, `AccountMenu`(이름·이메일·로그아웃) |
| `features/openpage/` | `OpenPage`와 예시 화면 4개. 항목을 누를 때마다 움직임을 처음부터 재생한다. 예시는 `role="img"` 그림이라 누를 수 없다 |
| `features/game/api/gameApi.ts` | 삭제 3개를 `fetch`에서 `apiFetch`로 옮김 |
| `useGameImport.ts`, `useBatchAnalysis.ts` | `EventSource`를 열기 전에 `ensureSession()`. 확인하는 동안 취소하면 열지 않는다 |

오픈페이지 예시 화면

- 움직임은 `openpage.css`의 `ex-*` 클래스이고 시작 시각은 `--d`(`utils/timing.ts`의 `at()`)로 준다. 키프레임에 시작 모습만 적어, 움직임이 꺼지면(`prefers-reduced-motion`) 그대로 마지막 장면이 보인다
- 보드는 `react-chessboard`의 기물 그림만 빌려 직접 그린다(`ExampleBoard`). 수 하나가 움직이고 기물이 잡히는 장면만 필요하다
- 게임 줄은 실제 화면의 `ResultBoard`·`PlayersLine`·`DateTile`·`TimeControlChip`을 그대로 쓴다

### 문서 오류 수정

`docs/guide.md`, `frontend/DESIGN_SYSTEM.md`가 게임 목록에서 「블런더 0개는 안 적는다」고 했지만 실제 화면은 0도 적는다. 화면에 맞춰 고쳤다.

## 검증 (2026-12-26)

| 단계 | 돌린 것 | 결과 |
|---|---|---|
| 백엔드 전체 | `./gradlew test` | 775개 중 실패 0, 건너뜀 4 |
| 프론트 전체 | `vitest run`, `eslint`, `pnpm build` | 674개 통과, 오류 없음 |
| 실서버(실제 `.env`) | 구글로 이동 | 구글이 리디렉션 URI를 받아들이고 로그인 화면이 뜬다. 구글에 다녀와도 가려던 주소가 남는다 |
| 실서버(버릴 DB) | 재발급, 가려던 화면 복귀, 가져오기·분석(SSE), 게임 삭제, 폴더 생성, 로그아웃, 다른 탭 로그아웃, Swagger | 액세스 토큰이 없는 상태에서 시작해도 모두 이어진다. CSRF 헤더가 없으면 403. 로그아웃하면 `login_sessions` 행이 지워진다 |
| 화면 | 오픈페이지 4장면 × 1440·390px × 라이트·다크, 로그인 페이지, 계정 메뉴, 움직임 줄이기 | 가로 넘침 없음 |

- 실제 구글 계정 로그인도 개발 서버에서 성공했다(사용자·구글 연결·세션이 하나씩 생겼다). 가입 거절, 구글 통신 장애 같은 실패 경로는 구글 응답을 흉내 낸 `SecurityConfigTest`로만 확인했다
- 패치 노트: `docs/patch-notes/2026-12-26_login.md`(2.0.0)
- 비로그인 방문자는 첫 화면에서 401이 두 번(내 정보, 재발급) 콘솔에 남는다. HttpOnly 쿠키가 있는지 스크립트가 알 수 없어 물어봐야 한다
