# Chessriend Frontend

React 19 + TypeScript + Vite 기반의 체스 리뷰 UI. 백엔드(Spring, `:8081`)와 REST + SSE로 통신한다.

> 컨벤션 상세: [`CONVENTIONS.md`](CONVENTIONS.md) · 디자인 토큰: [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md) · 테스트: [`TESTING.md`](TESTING.md)

---

## 실행 / 빌드 / 테스트

```bash
pnpm install
pnpm dev            # http://localhost:5173 ('/api' → http://localhost:8081 프록시)
pnpm build          # tsc -b 타입체크 + Vite 번들 → dist/
pnpm lint           # eslint
pnpm test           # vitest watch
pnpm test:run       # 1회 실행
pnpm test:coverage
```

> **백엔드가 떠 있어야** 데이터가 보인다. Stockfish WASM 멀티스레드를 위해 dev 서버는 COOP/COEP 헤더를 설정한다(`vite.config.ts`).

---

## 디렉터리 구조

```
src/
├── app/                    # 앱 셸 (providers, router, Layout, queryClient)
├── features/auth/          # 로그인·가입·비밀번호 재설정, 계정 메뉴·계정 페이지, 접근 규칙
│   ├── api/                # authApi·accountApi, useMe(로그인 상태)·useAccount(로그인 수단), 뮤테이션, authKeys
│   ├── components/         # 페이지 5개(Login·Signup·ForgotPassword·ResetPassword·Account), 공용 폼 조각(AuthCard·AuthField·AuthNotice·CodeField·ResendButton), 계정 줄(AccountRow·PasswordRow·GoogleLinkDialogs), AccountMenu·RequireAuth·GuestOnly
│   ├── hooks/              # useSecondsUntil(남은 초)·usePasswordMail(비밀번호를 정하는 메일)
│   ├── types/              # User, Account
│   └── utils/              # credentials(입력 규칙)·authErrors(실패 문구)·pendingSignup(코드를 기다리는 가입)·returnTo(가려던 주소)·leaveTo
├── features/openpage/      # 로그인 전 첫 화면
│   ├── components/         # OpenPage·ExampleBoard·예시 화면 4개(Review·Games·Puzzle·Import)
│   ├── utils/              # timing(시작 시각)·exampleGames(가상 게임)
│   └── openpage.css        # 예시 화면의 움직임(ex-*)
├── features/game/          # 게임: 목록·가져오기·복기·폴더
│   ├── api/                # gameApi, folderApi, React Query 훅, queryKeys
│   ├── components/         # 페이지·복기 UI·목록 LNB·필터·표시 조각
│   ├── hooks/              # useStockfish, useBatchAnalysis, useGameImport 등
│   ├── stores/             # boardStore (Zustand)
│   ├── types/game.ts       # 도메인 타입
│   ├── utils/              # 분석 요약·cp loss·기보 기호·화살표·필터·시간 분류·엔진 탐색 순서
│   ├── constants.ts        # 실시간 평가 상한(LIVE_EVAL_*)
│   └── index.ts            # 배럴 export
├── features/puzzle/        # 퍼즐: 내 게임의 전술 장면·내 실수 장면 풀기
│   ├── api/                # puzzleApi, React Query 훅·뮤테이션, queryKeys
│   ├── components/         # PuzzlePage·ModeSegment·LNB(테마·내 실수)·Solver·Analysis·Board·MoveList·ThemeTag
│   ├── types/puzzle.ts     # Puzzle(TacticPuzzle | MistakePuzzle), PuzzleMode, GamePhase, PuzzleTheme, PuzzleOutcome 등
│   └── utils/              # 세션·기보 타임라인·실전 비교·테마·포맷
├── features/patchnote/     # 패치 노트: 버전별 글 보기, N 배지, 푸터 링크
│   ├── api/                # patchNoteApi, React Query 훅(staleTime: Infinity)
│   ├── components/         # PatchNotePage·LNB·Article·Markdown·NewBadge·VersionLink
│   ├── hooks/              # useUnreadPatchNote
│   ├── stores/             # patchNoteStore (localStorage persist)
│   ├── types/patchNote.ts  # PatchNoteSummary, PatchNote, PatchType
│   └── utils/              # patchVersion (버전 비교·묶기·날짜·라벨)
├── features/settings/      # 브라우저별 설정 (헤더 "설정" 다이얼로그)
│   ├── components/         # SettingsDialog
│   ├── hooks/              # useThemeSync (<html class="dark">)
│   ├── stores/             # settingsStore (localStorage persist)
│   └── utils/              # theme (resolveTheme, applyTheme)
├── shared/                 # 공용 (2개 이상 feature가 공유)
│   ├── api/                # apiClient, visitorId (익명 UUID 헤더)
│   ├── components/         # Dropdown, ConfirmDialog, ContextMenu, Icon, Switch 등
│   ├── styles/             # buttonStyles, navStyles
│   ├── hooks/              # useConfirm, useDebouncedValue
│   └── types/api.ts        # PagedResponse 등
└── test/                   # vitest setup, MSW 핸들러, test-utils
```

---

## 라우팅 (`app/router.tsx`)

| 경로 | 컴포넌트 | 설명 |
|------|----------|------|
| `/` | `OpenPage` | 로그인 전 첫 화면. 로그인했으면 가려던 화면, 없으면 `/games` |
| `/login` | `LoginPage` | 구글·이메일 로그인. `?error=google`·`registered`면 실패 안내. 로그인했으면 `/`와 같음 |
| `/signup` | `SignupPage` | 이메일 가입 → 메일로 받은 코드 입력. 로그인했으면 `/`와 같음 |
| `/forgot-password` | `ForgotPasswordPage` | 비밀번호 재설정 메일 요청 |
| `/reset-password#token=…` | `ResetPasswordPage` | 메일의 링크로 연다. 새 비밀번호를 정하면 `/login`으로 |
| `/games` | `GameListPage` | LNB(폴더·오프닝별) + 필터 + 목록·페이지네이션·일괄 작업 |
| `/games/:id` | `GameDetailPage` → `GameViewer` | 복기 화면 (`?move=N` 시작 수, `&line=uci,…` 저장 전 변형선) |
| `/puzzles` | `PuzzlePage` | 퍼즐 — 「전술 \| 내 실수」 탭, 테마·종류·장면 메뉴 + 무작위 풀기 |
| `/import` | `ImportPage` | 온라인 가져오기 / PGN 붙여넣기 + 가져온 게임 목록 |
| `/account` | `AccountPage` | 닉네임·비밀번호 변경, 구글 연결과 끊기. `?google=`은 구글에 다녀온 결과(읽고 지운다) |
| `/patch-notes` | `PatchNotePage` | 버전 목록 + 마크다운 본문 (화면 상태로 버전 선택) |

`/games`·`/games/:id`·`/puzzles`·`/import`·`/account`는 `RequireAuth` 아래에 있어 로그인하지 않으면 `/login`으로 간다. 새 화면도 로그인이 필요하면 그 아래에 넣는다.

설정은 페이지가 아니라 헤더의 **"설정" 다이얼로그**(`SettingsDialog`)다 — 복기 중에도 보드 상태를 잃지 않고 열 수 있다.

---

## 상태 관리

### 서버 상태 — React Query

- 모든 서버 데이터는 `useQuery` / `useMutation`으로 다룬다.
- 쿼리키는 `queryKeys.ts`에 중앙화(`gameKeys`, `folderKeys`, `puzzleKeys`, `patchNoteKeys`, `authKeys`).
- 뮤테이션 성공 시 관련 키를 무효화한다.
- 로그인 상태는 `useMe()` 하나로 본다(`null` = 로그인 안 함, `undefined` = 확인 중). 어느 요청이든 401로 끝나면 `app/queryClient.ts`가 `null`로 바꾸고, `RequireAuth`가 로그인 페이지로 보낸다.
- `/api/auth/**`의 401은 비밀번호가 틀렸다는 뜻이라 `apiFetch`가 재발급하지 않는다. 다시 보내면 틀린 횟수가 두 번 오른다. 같은 까닭으로 계정 페이지에서 비밀번호가 틀리면 401이 아니라 400이 온다.

### 클라이언트 상태 — Zustand (`stores/boardStore.ts`)

보드 뷰 상태 전용. **개별 셀렉터로만 구독**한다(`useBoardStore((s) => s.currentFen)`).

- **메인라인 / 변형선**: 수·FEN 배열, 현재 인덱스, 저장된·저장 전 변형선 상태
- **주석 / 화살표 / 분석**: 수별 메모, 포지션별 화살표(`selectCurrentArrows`), `analysis`·`classificationByMove`
- `makeMove(from, to)`: 다음 기보 수와 같으면 그대로 전진, 다르면 분석 완료 상태일 때 변형선 생성·분기

설정은 별도 `settingsStore`(엔진 최선수 화살표, 복기 보드의 수 피드백, 화면 테마)로 localStorage에 저장한다.

---

## API 호출 (`features/game/api/`, `shared/api/apiClient.ts`)

- `apiClient.ts`: `apiFetch<T>()` 래퍼 — 비2xx 응답을 `ApiError`로 던지고 204를 처리. GET이 아니면 CSRF 헤더를 붙이고, 401이면 토큰을 재발급해 한 번 더 보낸다.
- `gameApi.ts`: REST 함수 + **EventSource(SSE)** 두 종(`/analysis/run`, `/import`) + 누르기 전 확인용 `fetchImportStatus`(`/import/status`)·`fetchAnalysisRunStatus`(`/analysis/run/status`).
- `folderApi.ts`: 폴더 CRUD와 게임 넣기/빼기.
- `shared/api/visitorId.ts`: 익명 UUID를 `X-Visitor-Id` 헤더로 보낸다(인증 아님, 퍼즐 풀이 기록·분석 한도 구분용). `EventSource`인 `/analysis/run`만 쿼리 `visitorId`로 보낸다.
- `queries.ts` / `mutations.ts`: 조회·변경 훅 모음.

> 서버 호출은 모두 `apiFetch`로 한다. `fetch`를 직접 쓰면 CSRF 헤더가 빠져 403이 되고 토큰도 재발급되지 않는다.
>
> `EventSource`는 401을 읽지 못하므로 열기 직전에 `ensureSession()`으로 토큰을 살린다(`useGameImport`, `useBatchAnalysis`).
>
> `EventSource`는 429 응답을 읽지 못해 가져오기 쿨다운은 `/import/status`, 분석 한도는 `/analysis/run/status`로 요청 전에 먼저 조회한다.

---

## 커스텀 훅 (`features/game/hooks/`)

| 훅 | 역할 |
|----|------|
| `useStockfish` | 브라우저 Stockfish WASM 초기화·NNUE 로드, 맡긴 FEN을 상한(깊이·시간)까지 탐색하며 깊어질 때마다 평가 갱신 |
| `useBatchAnalysis` | `/analysis/run` SSE 구독, 취소 시 generation으로 stale 이벤트 무시 |
| `useGameImport` | `/import` SSE 구독, 0건 완료 시 `noNewGames` 처리·상태 쿼리 무효화 |
| `useImportStatus` | 닉네임 디바운스(0.4초) 후 마지막 게임 시각·쿨다운 조회 |
| `shared/hooks/useDebouncedValue` | 입력이 지정 시간 동안 멈춘 뒤 값 반환 |
| `shared/hooks/useConfirm` | 네이티브 `confirm()` 대체(`Promise<boolean>`) |

> **저장된 평가와 실시간 평가**: 평가 막대·깊이 숫자·최선수 화살표는 실시간 평가를 쓴다. 분석한 메인라인 수의 막대는 저장된 `evalAfter`로 시작해 실시간 탐색이 더 깊어지면 넘어간다. 수 분류·그래프·메모 칸의 평가는 늘 저장된 분석을 쓴다.

---

## 주요 컴포넌트 (`features/game/components/`)

| 컴포넌트 | 역할 |
|----------|------|
| `GameListPage` | LNB + 최근 게임/오프닝 머리판 + 필터 + 목록·일괄 작업(`keepPreviousData`) |
| `GameLnb` | 모든 게임 / 내 폴더 / 오프닝별(패밀리 → 바리에이션 트리) |
| `GameFilters` | 결과·시간 아이콘·분석 여부·플랫폼·상대 레이팅 필터 |
| `OpeningHeader` | 고른 오프닝 전체의 끝 장면·수순·승무패·평균 cp loss 머리판 |
| `LatestGameSpotlight` | 필터 없는 첫 화면 상단의 가장 최근 게임 카드 |
| `GameBadges` | 목록 행 표시 조각(`ResultBoard`, `PlayersLine`, `CpMeter`, `ErrorCounts` 등) |
| `TimeCategoryIcon` | 시간 분류 아이콘(`TimeModeIcon`, `@/features/game` export)과 칩 |
| `MiniBoard` | FEN 기반 작은 보드 그림(`@/features/game` export) |
| `GameListItem` | 목록 행 UI와 우클릭 메뉴(이름 변경 / 폴더에 추가) |
| `NameDialog` | 새 폴더·폴더 이름 변경·게임 이름 변경 공용 입력 창 |
| `ImportPage` / `PgnImportForm` / `ImportedGameRow` | 온라인/PGN 가져오기 설정 패널과 실시간 진행 목록 |
| `GameDetailPage` | `GameViewer` 마운트 (수 없는 게임은 정보 영역만 표시) |
| `GameViewer` | 복기 핵심 컨테이너 — 한 화면 레이아웃(`.review-layout`), 분석 SSE, 엔진 최선수 조립 |
| `PlayerBar` | 복기 패널 상단 대국자 두 줄 — 결과·시계·잡은 기물·분류 개수·평균 cp loss |
| `EvalGraph` | 수별 백 승률 그래프 — 블런더·실수 점 표시, 클릭 시 해당 수로 이동 |
| `GameBoard` | react-chessboard 래퍼 — 이동 힌트·화살표·방금 둔 수·수 피드백 배지 |
| `MoveList` | 2열 기보, 변형선 표시·저장·우클릭 삭제, 현재 수 자동 스크롤 |
| `PuzzleLineSaveButton` | `&line=` 저장 전 변형선이 있을 때 뜨는 일괄 저장 버튼 |
| `EvalBar` | 백/흑 승률 막대 |
| `ArrowHelp` | 도구 줄의 화살표 그리는 법 툴팁 |
| `AnalysisProgress` / `AnalysisSummary` | 분석 진행률 표시 / 진영별 분류·평균 cp loss 요약 표 |
| `CommentPanel` | 패널 하단 현재 수 영역 — 분류 칩·수 전후 평가·`!?` 표시·수별 메모 편집 |
| `GameInfoPanel` | "경기 정보" 탭 — 게임 메모·메타·분석 표·삭제 |
| `GameNote` | `GameNicknameHeader`(표시 전용) / `GameMemoSection`(메모 편집) |
| `BoardControls` | 처음/이전/다음/끝 버튼과 키보드 단축키 |

---

## 퍼즐 (`features/puzzle/`)

| 파일 | 역할 |
|------|------|
| `components/PuzzlePage` | 종류 탭 + LNB + 진행률 머리(전술만) + 무작위 퍼즐 출제·기록 관리 |
| `components/PuzzleModeSegment` | 「전술 \| 내 실수」 종류 세그먼트 |
| `components/PuzzleMistakeLnb` | 내 실수 탭 메뉴 — 모든 실수 / 종류별(블런더·실수) / 장면별(오프닝·미들게임·엔드게임) / 푼 퍼즐 포함 |
| `components/PuzzleThemeLnb` | 모든 퍼즐 / 남은 순 테마별 목록 / 완료한 테마 접이식 / 푼 퍼즐 포함 스위치 |
| `components/PuzzleSolver` | 퍼즐 풀이 보드 + 패널(기보·버튼·결과). 전술은 실전 비교, 내 실수는 정답 한 줄. 분석 모드로 전환 |
| `components/PuzzleAnalysis` | 풀고 난 뒤 분석 보드 — 평가 막대·엔진 줄·자유 수 두기·분석 기보 |
| `components/PuzzleAnalysisMoveList` | 상대 실수·정답 수순 2칸 줄과 수별 평가, 사용자 변형선 표시 |
| `hooks/usePuzzleEngine` | 퍼즐 수순 장면을 차례로 평가해 FEN별로 캐싱(탐색 중첩 방지) |
| `components/PuzzleMoveList` | 게임 수순 + 상대 실수 + 풀이 수 2열 기보 (풀이 완료 후 클릭 이동) |
| `components/ThemeTag` | 테마 태그 버튼 + 화면 경계를 피하는 설명 툴팁 |
| `components/PuzzleBoard` | react-chessboard 래퍼 — 힌트·직전/틀린 수·✓/✗ 배지 표시 |
| `components/PuzzleIcons` | 퍼즐 화면 공용 선 아이콘 모음 |
| `utils/puzzleSession` | 풀이 상태 머신(`useReducer`) — 정답·오답·괜찮은 수 되돌리기·힌트·`outcomeOf` 판정 |
| `utils/puzzleTimeline` | 게임 수순 SAN과 풀이 수를 재생해 기보 타임라인 생성 |
| `utils/puzzleThemes` | 테마 18종 한글 이름·설명 (원고·기준: `docs/puzzle-themes.md`) |
| `utils/puzzleFormat` | 정답 수순, 날짜, 평가 점수(`+0.3`·`-M2`·`1-0`) 포맷 |
| `utils/analysisLine` | 분석 보드용 정답 메인라인 + 사용자 변형선 상태 모델 |
| `utils/puzzleCompare` | 「내 실전과 비교」용 실전 수·정답 첫 수 장면 계산 |
| `utils/gameLink` | 「경기 보러 가기」 URL 생성 (`?move=`, 놓친 퍼즐·내 실수 퍼즐은 `&line=` 포함) |
| `utils/mistakeFilters` | 내 실수 종류·장면 라벨과 고른 메뉴 → 요청 파라미터 변환 |

> **설계 원칙**: 풀기 전에는 테마·상대 정보·정답 길이를 숨기고 기보 클릭을 막는다(답 노출 방지).

---

## 패치 노트 (`features/patchnote/`)

백엔드가 `docs/patch-notes` 마크다운을 그대로 내려 준다(`staleTime: Infinity`).

| 파일 | 역할 |
|------|------|
| `components/PatchNotePage` | 버전 목록 LNB + 글 본문 컨테이너 (열면 최신 버전 읽음 처리) |
| `components/PatchNoteLnb` | 둘째 자리(`v1.2`) 단위 버전 묶음 메뉴와 버전 읽는 법 안내 |
| `components/PatchNoteArticle` | 머리 정보 즉시 표시 + 본문 별도 조회 + 이전/다음 버전 이동 |
| `components/PatchNoteMarkdown` | react-markdown + remark-gfm 커스텀 렌더러 (`TEMPLATE.md` 규칙 대응) |
| `components/PatchNoteNewBadge` | 안 읽은 새 글이 있을 때 상단 메뉴 옆 **N** 표시 |
| `components/CurrentVersionLink` | 푸터의 현재 버전 링크 (`/patch-notes`) |
| `hooks/useUnreadPatchNote` | 최신 버전과 마지막으로 본 버전 비교 (첫 방문은 N 미표시) |
| `stores/patchNoteStore` | `lastSeenVersion` localStorage 저장 (더 새 버전일 때만 갱신) |
| `utils/patchVersion` | 숫자 기준 버전 비교·묶기·날짜 포맷·종류 라벨 매핑 |

> 종류(`type`)는 백엔드가 내려 주는 값을 그대로 쓰고 프론트에서 재계산하지 않는다(`.claude/rules/be-fe-sync.md`).

## 타입 / 유틸

- **타입**: `features/game/types/game.ts`, 공용 `shared/types/api.ts`(`PagedResponse<T>`).
- **`utils/classification.ts`**: `computeClassifications`는 현재 미사용이다. 희생 판정(`extractMoveContext`)이 **옛 규칙**이므로 백엔드(`ChesslibAdapter`/`MoveClassifier`)와 다르다.
- **`utils/cpLoss.ts` / `analysisStats.ts`**: 수별 cp loss(±1000 제한, `mate 0` 처리)와 진영별 통계 — 백엔드 `GameAnalysisSummary`와 같은 규칙.
- **기타 유틸**: `moveSymbols.ts`(기호·색), `outcome.ts`(소유자 기준 승무패), `arrows.ts`(화살표), `moveHints.ts`(이동 가능 칸), `moveNumber.ts`, `gameFilters.ts`, `timeCategory.ts`, `evalGraph.ts`(평가 그래프 좌표), `lastMove.ts`(방금 둔 칸), `material.ts`(잡은 기물).

---

## 스타일

- **Tailwind CSS v4** — `@tailwindcss/vite`, 별도 config 파일 없음.
- **UI 라이브러리 및 네이티브 UI 금지** — `<select>`·`confirm()`·`alert()` 대신 `shared/components` 사용.
- 토큰·버튼·왼쪽 메뉴·다크모드 패턴 전체는 [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md).

---

## 테스트

- **Vitest**(jsdom) + **Testing Library** + **MSW**(API 모킹).
- 셋업 `src/test/setup.ts`, 핸들러 `src/test/mocks/handlers.ts`, 커스텀 렌더 `src/test/test-utils.tsx`.
- 각 계층 아래 `__tests__/`에 위치.
- jsdom에서 `react-chessboard`는 포지션 전환 시 칸 크기를 못 재 throw하므로, 퍼즐 화면 테스트는 보드를 대역으로 바꿔 검증한다.

---

## 변경 시 주의사항

- **백엔드 계약 일치**: 엔드포인트·DTO 변경은 백엔드 `GameResponse.kt`·컨트롤러와 맞춘다(SSE는 `text/event-stream`, import는 `GET`).
- **분석 깊이 동기화**: `features/puzzle/constants.ts`의 `PUZZLE_EVAL_DEPTH`는 백엔드 `application.yml`의 `chess.engine.depth`와 lockstep(현재 18).
- **엔진 탐색 순서**: 장면을 바꿀 때 이전 탐색의 `bestmove`를 받기 전에 새 `go`를 보내지 않는다. 멈춘 탐색의 마지막 점수가 새 장면의 평가로 섞인다(`utils/engineSearch.ts`).
- **Zustand 구독**: 전체 store 구독 금지 — 개별 셀렉터만.
- **SSE 취소**: 새 import/analysis 시작 시 이전 EventSource를 닫고 generation을 증가시켜 stale 이벤트를 막는다.
- **이동 힌트 CSS**: `moveHints.ts`의 점·링은 `backgroundImage`로 그린다(`background` 단축 속성을 쓰면 지울 때 칸 색까지 사라진다).
- **퍼즐 엔진 순차 탐색**: `usePuzzleEngine`은 한 탐색이 끝난 뒤 다음을 요청한다(도중에 끊으면 결과가 섞일 수 있다).
- **옛 분류 유틸**: `utils/classification.ts`는 백엔드와 판정 규칙이 다르므로 다시 쓰려면 백엔드 기준으로 맞춘다.
