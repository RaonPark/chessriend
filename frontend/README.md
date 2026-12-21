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

> **백엔드가 떠 있어야** 데이터가 보인다(`pnpm dev`는 `/api`를 8081로 프록시). 백엔드 기동은 루트 [`README.md`](../README.md) 참고.
> Stockfish WASM 멀티스레드를 위해 dev 서버는 `Cross-Origin-Opener-Policy` / `Cross-Origin-Embedder-Policy` 헤더를 설정한다(`vite.config.ts`).

---

## 디렉터리 구조

```
src/
├── app/                    # 앱 셸
│   ├── providers.tsx       # React Query QueryClient + RouterProvider
│   ├── router.tsx          # 라우트 정의
│   └── Layout.tsx          # 상단 메뉴/설정/바닥글 (좁은 화면은 로고 글자를 숨기고 메뉴를 한 줄로)
├── features/game/          # 게임: 목록·가져오기·복기·폴더
│   ├── api/                # HTTP·SSE 호출(gameApi, folderApi), React Query 훅, 쿼리키
│   ├── components/         # 페이지 + 보드/복기 UI + 목록 LNB·필터 + 목록 표시 조각(GameBadges·TimeCategoryIcon·MiniBoard)
│   ├── hooks/              # useStockfish, useBatchAnalysis, useGameImport, useImportStatus, useFolderEditing
│   ├── stores/             # boardStore (Zustand)
│   ├── types/game.ts       # 도메인 타입
│   ├── utils/              # 분석 요약·cp loss·기보 기호·화살표·수 번호·필터·시간 분류 등
│   ├── constants.ts        # ANALYSIS_DEPTH 등
│   └── index.ts            # 배럴 export
├── features/puzzle/        # 전술 퍼즐: 내 게임에서 상대가 실수한 순간 풀기
│   ├── api/                # puzzleApi(무작위·테마별 수·결과 기록), React Query 훅·뮤테이션, 쿼리키
│   ├── components/         # PuzzlePage · PuzzleThemeLnb(테마 메뉴) · PuzzleSolver(보드 + 패널) · PuzzleAnalysis(풀고 난 뒤 분석 보드) · PuzzleBoard(✓/✗ 표시) · PuzzleMoveList(기보) · ThemeTag(설명 툴팁) · PuzzleIcons
│   ├── types/puzzle.ts     # Puzzle, PuzzleTheme, PuzzleOutcome 등
│   └── utils/              # puzzleSession(풀이 상태 머신) · puzzleTimeline(기보 재생) · puzzleCompare(실전 수·정답 첫 수 장면) · puzzleThemes(한글 이름·설명) · puzzleFormat
├── features/patchnote/     # 패치 노트: 버전별 글 보기, 상단 메뉴 N 표시, 푸터 버전 링크
│   ├── api/                # patchNoteApi(목록·버전별 글), React Query 훅(staleTime: Infinity), 쿼리키
│   ├── components/         # PatchNotePage · PatchNoteLnb(버전 목록) · PatchNoteArticle · PatchNoteMarkdown · PatchNoteNewBadge · CurrentVersionLink
│   ├── hooks/              # useUnreadPatchNote (안 읽은 새 글이 있는지)
│   ├── stores/             # patchNoteStore (마지막으로 본 버전, Zustand persist → localStorage)
│   ├── types/patchNote.ts  # PatchNoteSummary, PatchNote, PatchType
│   └── utils/              # patchVersion(버전 비교·묶기·날짜, 종류 라벨)
├── features/settings/      # 브라우저별 설정 (헤더 "설정" 다이얼로그)
│   ├── components/         # SettingsDialog
│   ├── hooks/              # useThemeSync (테마 → <html class="dark">)
│   ├── stores/             # settingsStore (Zustand persist → localStorage)
│   └── utils/              # theme (resolveTheme, applyTheme)
├── shared/                 # 공용
│   ├── api/apiClient.ts    # fetch 래퍼 + ApiError
│   ├── api/visitorId.ts    # 브라우저 익명 방문자 ID (X-Visitor-Id 헤더)
│   ├── components/         # Dropdown, ConfirmDialog, ContextMenu(우클릭 메뉴), LoadingSpinner, ErrorMessage, ChessKing, Icon(Lucide 선 아이콘), Switch
│   ├── styles/             # buttonStyles(BTN_PRIMARY 등) · navStyles(왼쪽 메뉴 항목 색)
│   ├── hooks/useConfirm.ts # Promise 기반 확인 다이얼로그
│   ├── hooks/useDebouncedValue.ts # 입력이 멈춘 뒤의 값
│   └── types/api.ts        # PagedResponse 등
└── test/                   # vitest setup, MSW 핸들러, test-utils
```

---

## 라우팅 (`app/router.tsx`)

| 경로 | 컴포넌트 | 설명 |
|------|----------|------|
| `/` | → `/games` 리다이렉트 | |
| `/games` | `GameListPage` | LNB(내 폴더·오프닝별) + 「가장 최근」 게임 + 오프닝 머리판(오프닝을 골랐을 때) + 필터 + 목록·페이지네이션·일괄 삭제/폴더에 추가 |
| `/games/:id` | `GameDetailPage` → `GameViewer` | 애칭 + 대국자 바·보드 + 기보·메모 / 경기 정보 탭. `?move=N`(0-based ply)이면 그 수에서 연다(퍼즐 → 경기 보러 가기). `&line=uci,uci,…`가 함께 오면 그 장면에서 그 수순을 저장 전 변형선으로 넣고 「변형선 저장」 버튼을 둔다(실전에서 놓친 퍼즐의 정답) |
| `/puzzles` | `PuzzlePage` | 전술 퍼즐 — 왼쪽 테마 메뉴 + 무작위 퍼즐 풀기 (보드 + 오른쪽 패널) |
| `/import` | `ImportPage` | 왼쪽 설정(온라인 가져오기 / PGN 붙여넣기) + 오른쪽 가져온 게임 |
| `/patch-notes` | `PatchNotePage` | 패치 노트 — 왼쪽 버전 목록 + 글. 주소에 버전을 넣지 않고 화면 안에서 고른다 |

설정은 페이지가 아니라 헤더의 **"설정" 다이얼로그**(`SettingsDialog`)다 — 복기 중에도 보드 상태를 잃지 않고 열 수 있다.

---

## 상태 관리

### 서버 상태 — React Query

- 모든 서버 데이터는 `useQuery` / `useMutation`(`features/game/api/`)으로 다룬다.
- 쿼리키 팩토리는 `queryKeys.ts`에 중앙화(`gameKeys.list(filters)`, `gameKeys.detail(id)`, `gameKeys.openings()`, `folderKeys.all`).
- 뮤테이션 성공 시 관련 키를 무효화(삭제 → `gameKeys.lists()`, 주석/분석/애칭·메모 → `gameKeys.detail(id)`, 폴더 변경 → `folderKeys.all` + `gameKeys.lists()`).

### 클라이언트 상태 — Zustand (`stores/boardStore.ts`)

보드 뷰 상태 전용. **개별 셀렉터로만 구독**한다(`useBoardStore((s) => s.currentFen)`) — 전체 store 구독은 불필요한 리렌더를 유발.

관리하는 영역:
- **메인라인**: `mainlineMoves`, `mainlineFens`, `currentIndex`, `currentFen`
- **변형선**: `isInVariation`, `variationMoves/Fens`, `variationStartIndex`, `activeVariationIndex`(저장된 변형선 안이면 그 인덱스)
- **주석**: `moveComments`, `savedVariations`, `annotationsDirty`
- **화살표**: `moveArrows`(메인라인), 저장된 변형선의 `moveArrows`, `draftVariationArrows`(저장 전 변형선) — `selectCurrentArrows`
- **분석**: 백엔드 `analysis`, 수별 `classificationByMove`

`makeMove(from, to)`는 chess.js로 합법수 검증 후,
- 메인라인에서 다음 기보 수와 같으면 **변형선 없이 한 수 앞으로**(분석 전에도),
- 다르면 분석 완료 상태일 때 변형선을 생성한다. 저장된 변형선 중간에서 다른 수를 두면 원본은 두고 새 변형선으로 분기한다.

설정은 별도 `settingsStore`(엔진 최선수 화살표, 화면 테마)로 localStorage에 저장한다.

---

## API 호출 (`features/game/api/`, `shared/api/apiClient.ts`)

- `apiClient.ts`의 `apiFetch<T>()`가 fetch를 감싸 비2xx 응답을 `ApiError`로 던지고 204를 처리.
- `gameApi.ts`가 엔드포인트별 함수 + **EventSource(SSE)** 두 종을 제공:
  - `GET /api/games/{id}/analysis/run` — 백엔드 분석 진행률/결과
  - `GET /api/games/import?source=...` — 가져오기 스트림
- `fetchImportStatus(source, username)` — `GET /api/games/import/status`. 가져오기 쿨다운(429)은 EventSource가 읽지 못하므로 화면이 누르기 전에 조회한다(React Query, `gameKeys.importStatus`)
- `folderApi.ts`: 폴더 목록·생성·이름 변경·삭제·게임 넣기/빼기.
- `shared/api/visitorId.ts`: 로그인 전이라 브라우저마다 익명 UUID 를 localStorage(`chessriend-visitor-id`)에 만들어 두고 `visitorHeaders()`로 `X-Visitor-Id` 헤더를 붙인다(퍼즐 API가 사용). 인증이 아니라 "이 브라우저가 푼 퍼즐" 구분용.
  - 저장된 값이 UUID 가 아니면 새로 만든다. localStorage 를 못 쓰면 그 탭에서만 메모리 ID 를 쓴다.
  - `crypto.randomUUID`가 없는 환경(http 배포)에선 `getRandomValues`로 v4 UUID 를 만든다.
- `queries.ts`(`useGames`, `useGame`, `useFolders`, `useOpeningGroups` — 오프닝 패밀리 → 바리에이션 2단계), `mutations.ts`(삭제·주석·분석·애칭/메모 저장, 폴더 변경).

---

## 커스텀 훅 (`features/game/hooks/`)

| 훅 | 역할 |
|----|------|
| `useStockfish` | 브라우저 Stockfish WASM(`@lichess-org/stockfish-web`) 초기화·NNUE 로드·FEN 평가(depth 18, 백 관점 정규화). 시작 포지션/사용자 변형선의 **실시간** 평가에 사용. `evaluationFen`은 `evaluation`이 어느 포지션의 값인지, `onResult(fen, result)` 옵션은 탐색이 끝날 때마다 불린다(퍼즐 분석 보드가 여러 장면을 차례로 평가해 모을 때) |
| `useBatchAnalysis` | `/analysis/run` SSE 구독 → `progress` 누적, `complete`에서 전체 `GameAnalysis` 수신. 취소 시 generation 으로 stale 이벤트 무시 |
| `useGameImport` | `/import` SSE 구독 → 게임 1개씩 수신·표시, `complete`에서 목록 무효화. 0개로 끝나면 오류가 아니라 `noNewGames`(「새로 가져올 게임이 없습니다.」). 끝나거나 실패하면 가져오기 상태(`gameKeys.importStatuses()`)도 무효화 |
| `useImportStatus` | 닉네임 입력이 0.4초 멈추면 가져오기 상태 조회 → `{ latestGameAt, cooldownSeconds }`. 쿨다운은 받은 순간의 끝나는 시각으로 1초마다 줄여 센다(서버 값을 넘지 않음) |
| `shared/hooks/useDebouncedValue` | 값이 지연 시간 동안 안 바뀌면 그 값을 돌려준다(입력이 멈춘 뒤 조회) |
| `shared/hooks/useConfirm` | 네이티브 `confirm()` 대체. `Promise<boolean>` 반환(`ConfirmDialog`와 연동) |

> **평가 캐싱**: 분석 완료 후 메인라인 수는 저장된 `evalAfter`를 재사용(재평가 안 함). 시작 포지션·새 변형선만 `useStockfish`로 실시간 평가.

---

## 주요 컴포넌트 (`features/game/components/`)

| 컴포넌트 | 역할 |
|----------|------|
| `GameListPage` | LNB + 「가장 최근」(`LatestGameSpotlight`, 첫 페이지·필터 없을 때) 또는 오프닝 머리판(`OpeningHeader`) + 필터 + 목록·페이지네이션·선택 삭제·"폴더에 추가". 필터를 바꿔도 이전 목록을 띄워 둔다(`keepPreviousData`) |
| `GameLnb` | 모든 게임 / 내 폴더(생성·이름 변경·삭제) / 오프닝별(패밀리 6개 + 더보기). 오프닝은 패밀리 → 바리에이션 트리: 패밀리 이름을 누르면 패밀리 전체를 고르고 바리에이션을 펼친다, `›` 버튼(`aria-expanded`)은 펼치기·접기만. 바리에이션 목록 맨 끝 **기본형**(바리에이션 이름 없는 게임)은 흐린 글자, 이름 붙은 바리에이션이 없는 패밀리는 `›` 없이 자리만 비운다 |
| `GameFilters` | 결과(승·무·패) · 시간 아이콘 5개(불릿은 울트라불릿 포함) · 「분석한 게임만」(`Switch`) · 더 보기(플랫폼·상대 레이팅, 걸려 있으면 점) · 「초기화」 |
| `OpeningHeader` | 고른 오프닝의 머리판 — 끝 장면 `MiniBoard` · 수순 · 승무패 막대 · 분석한 게임의 cp loss 평균 (`useOpeningSummary`, 목록 필터와 상관없이 그 오프닝 전체) |
| `LatestGameSpotlight` | 가장 최근 게임 한 판을 크게 — 판(`ResultBoard large`) · 대국자 · 내 cp loss · 블런더/실수 · 「게임 복기」 |
| `GameBadges` | 목록 표시 조각 — `ResultBoard`(마지막 장면 + 아래 결과 띠, 내 색이 아래) · `PlayersLine` · `KingIcon`(다크의 흑 킹 윤곽선) · `DateTile`(`compact`) · `CpMeter` · `ErrorCounts`(0개는 안 적음) · `GameMarks`(폴더·메모) |
| `TimeCategoryIcon` | `TimeModeIcon`(불릿=총알, 블리츠=번개, 래피드=스톱워치, 클래시컬=모래시계, 일일 체스=해 — `@/features/game`으로도 내보냄) · `TimeControlChip` |
| `MiniBoard` | FEN으로 그리는 작은 판 (`@/features/game`으로도 내보냄) |
| `GameListItem` | 목록 행 — 날짜 칸(앞 행과 같은 날이면 비움) · 판 · 대국자·시간·오프닝·애칭/메모 · cp loss 미터 · 블런더/실수. 우클릭 메뉴(게임 이름 변경 / 폴더에 추가) |
| `NameDialog` | 이름 입력 창 — 새 폴더 · 폴더 이름 변경(중복 409 안내) · 게임 이름 변경(비우면 삭제) 공용 |
| `ImportPage` / `PgnImportForm` / `ImportedGameRow` | 왼쪽 설정 패널(탭 온라인/PGN · 플랫폼 카드 · 닉네임 · 「최근 N경기」 · 「기간 지정 (선택사항)」) + 오른쪽 「가져온 게임」(안내 → 진행 중 행이 하나씩 → 「총 N개 게임을 가져왔습니다.」 + 「내 게임에서 보기」 / 새 게임 없음 안내 / 오류). 닉네임 아래 「기간을 고르지 않으면 {마지막 게임 시각} 이후 게임만 가져옵니다.」(이때 경기 수 안내도 「마지막으로 가져온 게임 다음부터 순서대로 가져옵니다. …」로 바뀐다), 쿨다운 중엔 **가져오기 시작**을 끄고 「N초 뒤에 다시 가져올 수 있습니다.」 |
| `GameDetailPage` | 게임 이름 표시(`GameNicknameHeader`, 표시 전용) + `GameViewer` 마운트 (수 없는 게임은 대국자 바 + 경기 정보만) |
| `GameViewer` | **핵심 컨테이너** — 대국자 바·보드·탭(기보·메모 / 경기 정보) 조립, 분석 SSE 트리거, 엔진 최선수 |
| `PlayerBar` | 보드 위·아래 대국자 바 — 결과 배지, `!! ?? ? ?!` 개수, 평균 cp loss |
| `GameBoard` | react-chessboard 래퍼 — 둘 수 있는 칸 표시, 클릭/드래그로 두기, 우클릭 드래그 화살표, 엔진 최선수 화살표 |
| `MoveList` | 2열 기보(기보 기호), 변형선 표시·저장·우클릭 삭제, 수 번호. 보는 수가 보이게 스크롤한다 — 변형선의 갈라진 자리(첫 수 앞)면 변형선 상자까지 |
| `PuzzleLineSaveButton` | `&line=`으로 넣은 저장 전 변형선이 남아 있는 동안 기보 위에 두는 「변형선 저장」 — 변형선 저장 + 서버 저장(Ctrl+S)을 한 번에. 저장하거나 변형선을 나가면 사라진다 |
| `EvalBar` | 백/흑 승률 막대 |
| `AnalysisProgress` / `AnalysisSummary` | 분석 진행률 / 진영별 분류·평균 cp loss 표(설명 툴팁) |
| `CommentPanel` | 수별 메모 편집(분석 후 활성, 저장 전 변형선은 메모 저장 시 변형선도 저장) |
| `GameInfoPanel` | "경기 정보" 탭 — 게임 메모(`GameMemoSection`)·메타·분석 표·게임 삭제 |
| `GameNote` | `GameNicknameHeader`(게임 이름 표시 — 변경은 목록 우클릭) / `GameMemoSection`(게임 메모 편집) |
| `BoardControls` | 처음/이전/다음/끝 + 키보드 단축키(다이얼로그·메뉴 안 입력은 무시) |

---

## 전술 퍼즐 (`features/puzzle/`)

| 파일 | 역할 |
|------|------|
| `components/PuzzlePage` | 왼쪽 `PuzzleThemeLnb` + 본문(시안 C). 제목은 고른 테마 이름(없으면 「모든 퍼즐」), 오른쪽에 「N / 전체 완료」·「남은 N개」·진행 막대(`role="progressbar"`, 고른 테마 기준). 좁은 화면(`< md`)은 「테마」 버튼으로 메뉴를 펼친다. 무작위 퍼즐은 `useRandomPuzzle({ theme, includeSolved, seq, exclude })` — "다음 퍼즐"은 `seq`를 올리고 방금 퍼즐을 `exclude`로, 테마를 바꾸면 `exclude`를 비우고 `seq`를 올린다. 결과가 정해지면 `useRecordPuzzleAttempt`로 기록. 상태: 퍼즐 없음(빈 판 그림) / **다 풀었음**("푼 퍼즐 다시 풀기" → `includeSolved=true`, 「푼 퍼즐도 함께 나옵니다. 안 푼 퍼즐만 풀기」로 복귀) / 오류 |
| `components/PuzzleThemeLnb` | `nav aria-label="퍼즐 분류"` — 「모든 퍼즐」(남은 수) · 「테마별」(남은 퍼즐 많은 순, 설명은 `title`, 퍼즐 없는 테마는 숨김) · 「완료한 테마」(`<details>`, 체크 표시, 고른 테마가 여기 있거나 모두 풀었으면 펼침) · `Switch` 「푼 퍼즐 포함」. 테마 수를 못 받았거나 퍼즐이 없으면 「모든 퍼즐」만 |
| `components/PuzzleSolver` | 퍼즐 한 개 — **보드 + 패널(시안 C)**. `xl` 이상에서 `grid-cols-[minmax(0,1fr)_340px]`, 패널은 `xl:absolute xl:inset-0`으로 보드 높이에 맞춘다(좁은 화면은 세로로 쌓이고 기보 `max-h-64`). 풀 때 패널: 기보 → 같은 크기 3칸 버튼(힌트·정답 보기·건너뛰기). 틀리면 맨 위에 「실패」만(`role=status`). 상대·레이팅·시간 분류·날짜와 정답 길이는 두지 않는다(몇 수까지 봐야 하는지 드러내지 않게). 끝나면 `section aria-label="퍼즐 결과"`: 머리(원 안 체크/엑스 + 정답/실패 `role=status` + 힌트 사용, 오른쪽 `ThemeTag`, 직접 풀었으면 「실전에서 놓친 수를 찾았습니다.」/「실전에서도 찾은 수입니다.」)는 고정, 아래 「내 실전과 비교」(시간 분류 아이콘·날짜, `aria-pressed` 버튼 「실전에서 둔 수」·「정답」/「이번에 찾은 수」 — 누르면 보드가 그 수 뒤 장면, 다시 누르면 지금 장면. 「실전에서 둔 수」면 기보도 「실전 기보」로 바뀐다. 테마 설명, 「경기 보러 가기」)와 기보가 함께 스크롤된다. 버튼: 다시 풀기·분석·다음 퍼즐(`constants.ts`의 `PUZZLE_*_BUTTON`). **분석**을 누르면 `PuzzleAnalysis`로 바뀐다(✕로 돌아옴). 보드 칸 표시: 틀린 수 `bad`, 내 수(상대 응수 전·풀었을 때) `good`, 비교 중 직접 찾은 정답 첫 수 `good`(정답 보기로 본 수엔 없음). 결과(`outcomeOf`)가 처음 정해지는 순간 `onResult(outcome, hintUsed)`를 한 번 부른다(첫 오답이면 그 즉시 FAILED). 풀고 나면 기보 클릭·`←`/`→`로 보고 있는 기보 안에서 이동 |
| `components/PuzzleAnalysis` | 풀고 난 뒤 분석 보드 — 평가 막대 + 보드(양쪽 수 모두 둘 수 있음, 최선수 화살표는 설정 `showBestMoveArrow`를 따름) + 처음/이전/다음/끝 버튼·`←`/`→`. 패널: 분석 칩·✕(분석 끝내기), 엔진 줄("Stockfish 로딩 중..." / "퍼즐 수순 분석 중 n/m" / "Stockfish · depth N" + 최선수 SAN·점수), `PuzzleAnalysisMoveList`, 경기 보러 가기·다음 퍼즐 |
| `components/PuzzleAnalysisMoveList` | 분석 기보(`aria-label="분석 기보"`) — 상대 실수 + 정답 수순만 2칸 줄로, 칸마다 평가(`formatScore`, 아직이면 …). 정답 뒤에 이어 둔 수는 같은 줄에 남색으로, 정답 중간에서 갈라진 수순은 그 줄 아래 한 줄(연한 남색 배경, 테두리 막대 없음) |
| `hooks/usePuzzleEngine` | 분석 보드 엔진 — 퍼즐 수순의 장면(시작 + 정답 수마다)을 차례로 평가해 FEN별로 모으고, 그다음 지금 장면을 평가한다. 한 탐색이 끝나야 다음을 맡긴다(도중에 끊으면 값이 섞일 수 있어서). 이미 평가한 장면은 다시 평가하지 않는다 |
| `components/PuzzleMoveList` | 2열 기보(`aria-label="기보"`) — 게임 수순 + 상대의 실수(기보 기호 `?`/`??`) + 퍼즐에서 둔 수(`brand` 굵게). 테두리 없이 패널 안 남은 높이를 채운다(`className`으로 크기 제한). 보는 수는 `data-current`로 강조하고, 기보 상자 안에서만 스크롤해 보이게 한다(`ResizeObserver`로 실패/결과 블록이 붙어 영역이 줄어도 다시 맞춤, 페이지는 스크롤하지 않음). `onSelect`가 있을 때만(풀고 난 뒤) 수가 버튼이 된다 |
| `components/ThemeTag` | 테마 태그 버튼 — 마우스를 올리거나 포커스하면 설명 툴팁(`role="tooltip"`, `pointer-events-none`이라 아래 버튼 클릭을 가리지 않음). 화면 밖으로 나가지 않게 위/아래·왼/오른쪽 방향을 고른다 |
| `components/PuzzleBoard` | react-chessboard 래퍼 — 클릭/드래그, 둘 수 있는 칸(`moveHints` 공용), 직전 수(노랑)·틀린 수(벽돌 `loss`)·힌트 칸(출발 칸 세이지 `win` 테두리). `marker`(`{ square, type: 'good' \| 'bad' }`)를 주면 `squareRenderer`로 그 칸 오른쪽 위에 ✓(`win`)/✗(`loss`) 흰 테두리 원형 배지. 래퍼 `data-marker`("bad:f6")로 테스트에서 확인. 승급은 퀸 자동 |
| `components/PuzzleIcons` | 퍼즐 화면 선 아이콘(힌트·눈·건너뛰기·다시·다음·체크·엑스·분석·보드·처음/이전/다음/끝) — `currentColor`, `aria-hidden` |
| `utils/puzzleSession` | 순수 `useReducer` 상태 머신: `playing → opponent → … → solved`, `wrong → playing`, `revealing → revealed`. 출발·도착 칸이 맞으면 정답(승급 기물은 정답 것), 어떤 메이트든 정답, 불법 수는 무시. 첫 오답에서 `failed = true`, 실제로 둔 수는 `played`(UCI). `outcomeOf`: 틀린 적 있음 → FAILED, 안 틀리고 정답 보기 → REVEALED, 안 틀리고 풀기 → SOLVED(힌트 허용), 진행 중 → null |
| `utils/puzzleTimeline` | 기보 만들기 — 게임 수순(`history` SAN)을 시작 포지션부터 재생해 수마다 FEN·칸을 붙이고, 퍼즐에서 둔 수를 퍼즐 FEN 부터 이어 붙인다. 재생에 실패하면 그 뒤 게임 수는 FEN 없이 표시만(상대의 실수는 항상 퍼즐 FEN). `stepPly`는 FEN 있는 수만 건너 이동 |
| `utils/puzzleThemes` | 테마 18개의 한글 이름·설명. 체크메이트는 내 수 개수로 "N수 메이트". 설명 원고·판정 기준은 `docs/puzzle-themes.md` |
| `utils/puzzleFormat` | 정답 수순 표기(`2.Nc7+ Ke7 3.Nxa8`), 대국 날짜, 평가 점수(`+0.3` · `-M2` · 메이트된 장면 `1-0`) |
| `utils/analysisLine` | 분석 보드 수순 모델(순수 함수) — 정답 수순(메인라인) + 사용자가 둔 수순 하나 + 커서. 다음 수와 같으면 따라가고, 다르면 그 자리에서 새 수순(이전 수순은 버림). 이동·기보 줄(`buildAnalysisRows`) |
| `utils/puzzleCompare` | 「내 실전과 비교」 장면 — `playedPosition`(실전에서 둔 SAN 뒤), `solutionPosition`(정답 첫 UCI 뒤). `{fen, from, to, san, uci}`, 둘 수 없으면 null |
| `utils/gameLink` | 「경기 보러 가기」 주소 — `/games/{id}?move={moveIndex-1}`, 실전에서 놓친 퍼즐이면 `&line=정답 UCI` |

> 테마는 풀기 전에 보여주지 않는다(답을 알려주는 셈이라). 기보도 풀기 전엔 클릭이 안 된다(미리 수를 눌러 보는 걸 막으려고). jsdom 에선 react-chessboard 가 포지션 전환 때 칸 크기를 못 재 throw 하므로 퍼즐 화면 테스트는 보드를 대역으로 바꾼다. 대역은 받은 옵션을 남겨 두고 `onPieceDrop`으로 실제 수를 둬서 ✓/✗(`data-marker`)·실패·정답 흐름을 확인하고, 수 판정 세부는 `puzzleSession` 테스트가 맡는다. 테마별로 골라 풀기는 왼쪽 메뉴(`PuzzleThemeLnb`)가 맡는다 — 테마를 고르면 그 테마임을 알고 푸는 것이라 괜찮다.

---

## 패치 노트 (`features/patchnote/`)

글은 백엔드가 `docs/patch-notes`의 마크다운을 그대로 내려 준다(`GET /api/patch-notes`, `/api/patch-notes/{version}`). 배포할 때만 바뀌므로 두 쿼리 모두 `staleTime: Infinity`.

| 파일 | 역할 |
|------|------|
| `components/PatchNotePage` | 제목 + 「현재 버전 v…」, 왼쪽 `PatchNoteLnb` + 오른쪽 `PatchNoteArticle`(md 미만은 세로로 쌓는다). 고른 버전은 `useState`(기본은 최신)라 주소가 바뀌지 않는다. 열면 최신 버전을 본 것으로 기록(`markSeen`). 버전을 바꾸면 화면 맨 위로 스크롤. 상태: 로딩(목록 뼈대 + 스피너) / 오류(다시 시도) / 빈 목록 |
| `components/PatchNoteLnb` | `nav aria-label="버전 목록"` — `v1.2` 같은 둘째 자리까지로 묶고, 항목은 버전·날짜·제목 버튼(`aria-current`). 아래에 「버전 읽는 법」 |
| `components/PatchNoteArticle` | 머리(버전 배지·종류 칩·「최신」·날짜·제목·한 줄 예고)는 목록 응답으로 바로 그리고, 본문만 `usePatchNote(version)`로 받는다(로딩·오류 따로). 끝에 「이전 버전」·「다음 버전」 |
| `components/PatchNoteMarkdown` | react-markdown + remark-gfm. 패치 노트 양식의 모양을 알아보고 꾸민다 — 하이라이트 표(머리 칸이 모두 이모지 + 내용 한 줄) → 카드, `### 이름 — 어디서`, `※` 문단, `**확인 사항**` 상자, `> 💬 **개발자 코멘트**` 상자, `` `[영역]` `` 꼬리표, 제목·문단 맨 앞 이모지 간격, 문단 안 줄바꿈 유지, `---` 숨김. `PatchNoteInline`은 한 줄 예고용(코드·굵게·기울임만). 양식은 `docs/patch-notes/TEMPLATE.md`의 「앱 화면이 알아보는 모양」 |
| `components/PatchNoteNewBadge` | 상단 메뉴 **패치 노트** 옆 **N**(화면 읽기용 「새 패치 노트」). 안 읽은 새 글이 있을 때만 |
| `components/CurrentVersionLink` | 푸터의 `v1.2.1` 링크 → `/patch-notes`. 목록을 못 받으면 그리지 않는다 |
| `hooks/useUnreadPatchNote` | 최신 버전 > 마지막으로 본 버전이면 true. 처음 온 브라우저(본 기록 없음)는 지금 최신을 본 것으로 두고 N을 띄우지 않는다 |
| `stores/patchNoteStore` | `lastSeenVersion` — localStorage `chessriend-patch-notes`. `markSeen`은 더 새 버전일 때만 올린다(뒤로 가지 않음) |
| `utils/patchVersion` | `compareVersions`(숫자 비교, 틀린 모양은 가장 오래된 것으로), `groupByMinor`, 날짜 표기, `PATCH_TYPE_LABELS`(대규모 업데이트·업데이트·패치) |

> 종류(`type`)는 백엔드가 버전 모양으로 정해 내려 준다. 프론트는 다시 계산하지 않는다(`.claude/rules/be-fe-sync.md`).

## 타입 / 유틸

- **타입**: `features/game/types/game.ts`(`GameSource`, `TimeCategory`, `MoveClassification`, `GameAnalysis`, `MoveEvaluation`, `VariationResponse` 등), 공용 `shared/types/api.ts`(`PagedResponse<T>`).
- **`utils/classification.ts`**: `evalToCp`, `winPercent`(시그모이드), `classifyMove`, `detectBrilliant`, `computeClassifications` — 수 분류는 현재 백엔드에서 계산하므로 `computeClassifications`는 미사용. 이 파일의 희생 판정(`extractMoveContext`: 방어 없음 + 더 싼 공격자)은 **옛 규칙**이라, 백엔드의 현재 규칙(합법 수 기반 교환 계산 + 진 포지션 제외, `ChesslibAdapter`/`MoveClassifier`)과 다르다. 프론트 판정을 다시 쓰려면 백엔드 규칙에 맞춰야 한다.
- **`utils/cpLoss.ts` / `analysisStats.ts`**: 수별 cp loss(±1000 제한, 수 직후 `mate 0`은 둔 쪽 승) / 백·흑 분류 개수·평균 cp loss — 백엔드 `GameAnalysisSummary`와 같은 규칙.
- **`utils/moveSymbols.ts`**: 기보 기호(`!!` `??` `?` `?!`)·이름·색.
- **`utils/outcome.ts`**: `getOwnerOutcome`(소유자 기준 승/패/무), `getResultLabel`, `getPlayerBadge`(대국자 바 결과 배지).
- 기타: `arrows.ts`(화살표 색·최선수 화살표·중복 제거), `moveHints.ts`(둘 수 있는 칸 — 점·링은 `backgroundImage`. `background` 단축 속성을 쓰면 지울 때 칸 색까지 지워진다), `moveNumber.ts`(`2...Bc5`), `gameFilters.ts`(필터 값·LNB 선택 `LnbSelection` — 오프닝은 `variation` 없음 = 패밀리 전체 / 문자열 = 바리에이션 / `null` = 기본형, `openingFilterOf`로 목록 쿼리 파라미터, `selectionTitleParts`로 "패밀리 › 바리에이션" 제목), `timeCategory.ts`(시간 분류 한글 이름).

---

## 스타일

- **Tailwind CSS v4** — `@tailwindcss/vite` 플러그인, `index.css`의 `@import "tailwindcss";`. 별도 config 파일 없이 동작.
- **UI 라이브러리 금지**(MUI/shadcn 등) — 네이티브 HTML + Tailwind 커스텀 컴포넌트만.
- **네이티브 브라우저 UI 금지** — `<select>`·`confirm()`·`alert()` 대신 `shared/components`의 `Dropdown`·`ConfirmDialog` 사용.
- stone 면 + `brand`(호두나무)·`board-*`(보드 칸)·`win`/`loss`/`draw` 토큰(`index.css` `@theme`) + 다크모드(`dark:`, `-dark` 토큰) 필수. 버튼은 `shared/styles/buttonStyles`, 왼쪽 메뉴 항목은 `navStyles`. 분류 색: Brilliant=cyan, Only move(`!`)=sky, Blunder=red, Mistake=orange, Inaccuracy=yellow, 흥미로운 수(`!?`, 사용자 표시)=fuchsia.
- 토큰·패턴 전체는 [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md).

---

## 테스트

- **Vitest**(jsdom) + **Testing Library** + **MSW**(API 모킹).
- 셋업 `src/test/setup.ts`, 핸들러 `src/test/mocks/handlers.ts`, 커스텀 렌더 `src/test/test-utils.tsx`(Provider 래핑).
- api / components / hooks / stores / utils 각 계층에 `__tests__/`.

---

## 변경 시 주의사항

- **백엔드 계약 일치**: 엔드포인트·DTO 변경은 백엔드 `GameResponse.kt`·컨트롤러와 맞춰야 한다(SSE는 `text/event-stream`, import는 `GET`).
- **분석 깊이 동기화**: `constants.ts`의 `ANALYSIS_DEPTH`는 백엔드 `application.yml`의 `chess.engine.depth`와 lockstep(현재 18).
- **Zustand 구독**: 전체 store 구독 금지 — 개별 셀렉터만.
- **SSE 취소**: 새 import/analysis 시작 시 이전 EventSource를 닫고 generation을 증가시켜 stale 이벤트를 막을 것.
