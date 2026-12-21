# UI 전면 개편 — 메인·퍼즐·가져오기·패치 노트 작업내역

브랜치: `feat/ui-redesign` · 시작 2026-12-18

## 요청

- 화면 전체를 다시 그린다. 메인 화면(내 게임)부터 시안을 잡고, 같은 톤으로 퍼즐·가져오기·패치 노트까지 맞춘다.
- Refero 스킬(`.claude/skills/refero-design/`)을 넣어 쓰되 유료 MCP는 쓰지 않는다. refero.design 사이트도 자동으로 열지 않는다(이용 약관).

## 1. 시안 (확정 2026-12-18)

| 파일 | 내용 |
|---|---|
| `docs/mockups/home-ui.html` | 메인 화면. **② 빈티지 플랫 · ⑤ 보드 일체형**으로 확정 |
| `docs/mockups/redesign-pages-ui.html` | 퍼즐(**C 테마 메뉴 · 실전 비교**로 확정, A는 비교용) · 가져오기 · 패치 노트 |

### 공통 톤

- 바탕 `stone-100` / 다크 `#1b1917`, 패널 흰색 + `ring-stone-200` / 다크 `#232120`
- 주 버튼 호두나무색 `#7a4a24`(다크 `#d9a877`), 선택 강조는 보드 밝은 칸 색 `#f0d9b5`
- 결과·정답은 세이지 `#487261`, 패배·실패는 벽돌 `#ae5142`, 무승부 `#77716a`(다크는 각각 `#86b39d`·`#e38d7b`·`#a8a29e`)
- 시간 분류는 글자 대신 나무색 아이콘 하나(총알·번개·스톱워치·모래시계·해)
- 왼쪽 메뉴 236px + 본문, 최대 폭 1240px
- 지금의 amber 기반 `frontend/DESIGN_SYSTEM.md`는 구현 단계에서 이 톤으로 바꾼다

### 화면별로 정한 것

- **메인**: 판 썸네일(그 게임의 마지막 장면, 내 색이 아래) 아래 결과 띠 · 달력 칸 날짜 · cp loss 미터 · 블런더(`??`)·실수(`?`) 개수 · 맨 위 「가장 최근」 게임 · 오프닝을 고르면 그 오프닝 머리판(장면·수순·승무패·cp loss 평균) · 결과/시간/분석한 게임만 필터와 「초기화」
- **퍼즐 C**:
  - 왼쪽에 「모든 퍼즐 / 테마별(남은 퍼즐 많은 순) / 완료한 테마(접힘)」, 위에 「N / 전체 완료」 막대
  - 풀 때는 기보와 버튼만 보인다. 내 색 안내·안내 문구·테마는 숨긴다(퍼즐 3차 결정 유지)
  - 힌트는 출발 칸 테두리, 틀리면 「실패」만 보인다
  - 끝나면 「내 실전과 비교」: 실전 수와 정답을 누르면 보드가 바뀐다. 설명은 테마 설명을 쓰고, 「경기 보러 가기」 버튼을 둔다
- **가져오기**:
  - 왼쪽은 설정 폼, 오른쪽은 받은 게임 목록(메인 행과 같은 모양)
  - 「새 게임 없음」은 오류가 아닌 안내로 바꾼다
  - 오류 문구를 「가져오는 중 오류가 발생했습니다. / 닉네임이 맞는지 확인한 뒤 다시 시도해 주세요.」로 바꾼다
  - 완료 뒤 「내 게임에서 보기」 버튼을 둔다
- **패치 노트**:
  - 왼쪽 버전 목록은 메인 왼쪽 메뉴와 같은 모양
  - 개발자 코멘트는 옅은 보드 칸 색 상자, 확인 사항은 테두리 상자로 그린다

### 시안 단계에서 뺀 것과 이유

- 퍼즐 C의 처음 판(Codex 보강)에 있던 「흑 차례」·「가장 좋은 수를 찾아보세요.」·「다시 생각해 보세요」: 퍼즐 3차에서 뺀 것들이다(`docs/work-logs/puzzle/feat_tactic-puzzles_작업내역.md` 3차, `PuzzlePage.test.tsx`가 없음을 검사)
- 퍼즐마다 붙던 설명 문장: 저장된 곳도 만드는 코드도 없다. 테마 설명으로 바꿨다
- 「10+0」: 퍼즐 응답에는 시간 분류만 있다. 「래피드」로 바꿨다

## 2. 계약

### 둘 곳

모두 `game/` 안이다. 새 컨텍스트는 없다. 패치 노트(`patchnote/`)는 화면만 바뀐다.

### DB

**바뀌지 않는다.**

- 썸네일 장면은 읽을 때 수순으로 계산한다(`ChessRules.reconstructFens`)
- 「분석한 게임만」은 `game_analyses`에 행이 있는지(EXISTS)로 거른다
- 오프닝 머리판은 `games`와 `game_analyses`에서 모은다

### API

| 엔드포인트 | 요청 | 응답 (null 허용) | 에러 |
|---|---|---|---|
| `GET /api/games` (변경) | 기존 쿼리 + `timeCategory`를 **여러 개** 받는다(`?timeCategory=BULLET&timeCategory=BLITZ`, 하나만 보내던 호출은 그대로 동작) + `analyzed`(`true`면 분석한 게임만, 기본 `false`) | `content[].finalFen: String` 추가 — 마지막 수 뒤 장면, 수가 없으면 시작 장면. 나머지 필드 그대로 | 잘못된 enum 값 400 (기존) |
| `GET /api/games/import` (SSE, 응답만 변경) | 그대로 | 게임 이벤트의 `GameResponse`에 `finalFen` 추가 | 그대로 |
| `GET /api/games/openings/summary` (신규) | `openingFamily` 필수, `openingVariation`·`openingBase`(목록과 같은 규칙) | `family`, `variation?`, `line?: { fen, moves: [SAN] }`(오프닝 표에 이름이 없으면 null), `wins`·`draws`·`losses`(소유자 관점), `analyzedCount`, `avgAcpl?`(내 쪽 cp loss 평균, 분석한 게임이 없으면 null) | `openingVariation`과 `openingBase`를 같이 보내면 400 (목록과 같음), `openingFamily` 없으면 400 |

- 오프닝 머리판의 수순(`line`)은 `OpeningBook`에 이름으로 찾는 메서드를 더해 리체스 오프닝 표에서 꺼낸다. 같은 이름 줄이 여럿이면 가장 짧은 수순을 쓴다
- 오프닝 머리판은 목록의 결과·시간·분석 필터와 상관없이 그 오프닝 전체로 센다 (결과 필터를 걸면 승무패가 한쪽만 남아 의미가 없다)

> 구현 중 확인: 위 API 표의 「잘못된 enum 값 400 (기존)」은 사실이 아니다. `?timeCategory=NOPE`·`?source=NOPE`·`?ratingBand=NOPE` 모두 **500**이다. `main`도 같다 — `GlobalExceptionHandler`의 `Exception` 처리기가 WebFlux의 `ServerWebInputException`(값 변환 실패)을 받아 500으로 바꾼다. 이 브랜치에서 생긴 문제가 아니라 따로 고친다.

### BE↔FE 값 계약

- 새 enum은 없다. `timeCategory`는 기존 `TimeCategory`를 그대로 쓴다
- 필터의 시간 버튼은 다섯 개(불릿·블리츠·래피드·클래시컬·일일 체스)다
  - **불릿 버튼은 `BULLET`과 `ULTRABULLET`을 함께 보낸다**
  - `OTHER`(PGN 등 시간 정보 없음)는 버튼이 없고, 시간 필터를 켜지 않았을 때만 나온다
  - 행의 아이콘은 `ULTRABULLET`이면 총알, `OTHER`이면 아이콘 없이 「기타」
- 프론트 타입 추가: `GameResponse.finalFen`, `OpeningSummary`

### 계약 단계 결정 (2026-12-18 사용자 확인)

| 결정 | 고른 것 | 다른 선택지 | 이유 |
|---|---|---|---|
| 썸네일 장면(`finalFen`) | 읽을 때 수순을 재생해 계산 | `games.final_fen` 컬럼 + 기존 게임 채우기 | DB 변경·백필이 없고, 한 페이지 20판이면 계산 비용이 작다 |
| 오프닝 머리판 범위 | 그 오프닝 전체 | 목록 필터를 따름 | 결과 필터를 걸면 승무패가 한쪽만 남는다 |
| 울트라불릿 | 불릿 버튼에 포함 | 버튼을 따로 둠 | 시간 아이콘을 다섯 개로 유지한다 |
| 계약 전체 | 위 표대로 진행 | — | — |

### 프론트만 바뀌는 것 (API 변경 없음)

- 퍼즐:
  - 테마 메뉴는 이미 있는 `usePuzzleThemes`(`GET /api/puzzles/themes`)를 쓰고, `useRandomPuzzle`에 고른 테마를 넘긴다
  - 실전 비교는 `playedSan`·`foundInGame`·`game`(시간 분류·날짜)과 chess.js로 그린다
  - `PUZZLE_THEMES` 설명과 빈 상태 문구는 합니다체로 바꾼다
- 가져오기: 두 칸 배치, 오류·새 게임 없음 문구, 「내 게임에서 보기」
- 패치 노트: 모양만 바뀐다
- 공통: 시간 분류 아이콘을 공용 컴포넌트로 만들고, `DESIGN_SYSTEM.md`와 `.claude/rules/ui.md`의 색 표를 새 톤으로 바꾼다

## 3. 구현

### 백엔드

| 파일 | 바뀐 것 |
|---|---|
| `domain/GameSearchCriteria.kt` | `timeCategory` 하나 → `timeCategories: Set`, `analyzedOnly` 추가 |
| `domain/OpeningSummary.kt` (새) | 오프닝 머리판 값 — 수순, 승무패, 분석한 게임 수, cp loss 평균 |
| `port/in/GetOpeningSummaryUseCase.kt`, `application/OpeningSummaryService.kt` (새) | 오프닝 이름으로 수순(`OpeningBook.lineOf`)과 전적(`GameRepository.countOutcomes`)을 모으고, 분석한 게임의 소유자 색(`findAnalyzedOwnerColors`)과 분석(`GameAnalysisRepository.findByGameIds`, 한 번에)으로 내 쪽 cp loss 평균을 낸다. cp loss는 저장된 값이 없어 읽을 때 계산한다 — 한 오프닝에 분석한 게임이 수백 판이면 느려질 수 있다. `openingFamily`가 없거나 `openingVariation`·`openingBase`를 같이 보내면 `IllegalArgumentException`(→ 400) |
| `port/in/GetGameUseCase.kt`, `application/GetGameService.kt` | `finalFenOf(game)` — 수순을 재생해 마지막 장면 |
| `port/out/GameRepository.kt`, `adapter/out/persistence/GamePersistenceAdapter.kt` | 시간 분류 `IN (…)`, 분석 여부 `EXISTS (game_analyses)`, `countOutcomes`(한 번의 집계 쿼리), `findAnalyzedOwnerColors` |
| `port/out/OpeningBook.kt`, `adapter/out/chess/LichessOpeningBook.kt` | `lineOf(name)` — 이름이 정확히 같은 줄. 여럿이면 가장 짧은 수순, 없으면 null |
| `adapter/in/web/GameController.kt`, `GameResponse.kt` | `timeCategory` 여러 개·`analyzed` 쿼리, `GET /api/games/openings/summary`, 응답에 `finalFen` |

### 프론트 — 공통

| 파일 | 내용 |
|---|---|
| `src/index.css` | `@theme`에 개편 토큰: `brand`, `board-light`·`board-dark`·`board-ink`, `win`·`loss`·`draw`, `blunder`·`mistake`, `mode`, 다크 면 `page-dark`·`header-dark`·`surface-dark` (각각 `-dark` 짝) |
| `shared/styles/buttonStyles.ts` (새) | `BTN_PRIMARY`·`BTN_SECONDARY`·`ICON_BTN`·`ICON_BTN_DANGER` — 화면마다 따로 쓰던 버튼 클래스를 모았다 |
| `shared/styles/navStyles.ts` (새) | 왼쪽 메뉴 항목 색 `NAV_ITEM_ACTIVE`·`IDLE`·`MUTED`. 게임 목록·퍼즐·패치 노트가 함께 쓴다 |
| `shared/components/Icon.tsx` (새) | 선 아이콘 19종. path는 Lucide(ISC) — `public/THIRD_PARTY_NOTICES.txt`에 고지 |
| `shared/components/Switch.tsx` (새) | `role="switch"` 켜고 끄기. 「분석한 게임만」(게임 목록)과 「푼 퍼즐 포함」(퍼즐)이 같은 모양을 쓰게 옮겼다 |
| `ConfirmDialog`·`ContextMenu`·`Dropdown`·`ErrorMessage`·`LoadingSpinner`, `NameDialog`, `SettingsDialog` | amber·gray → stone·`brand`. `NameDialog` 문구는 합니다체로 |
| `app/Layout.tsx` | 흰 상단 메뉴 + 아래 2px 선으로 지금 화면 표시. 좁은 화면(`< sm`)은 로고 글자를 숨기고(`sr-only`) 메뉴를 한 줄로 둔다 |
| `frontend/DESIGN_SYSTEM.md`, `.claude/rules/ui.md` | 새 토큰·공유 스타일·컴포넌트로 다시 썼다 |

### 메인 (내 게임)

| 파일 | 내용 |
|---|---|
| `components/MiniBoard.tsx` (새) | FEN으로 그리는 작은 판 (`finalFen`, 내 색이 아래) |
| `components/GameBadges.tsx` (새) | `ResultBoard`(판 + 아래 결과 띠), `PlayersLine`, `KingIcon`, `DateTile`, `CpMeter`, `ErrorCounts`, `GameMarks`, `CheckMark` |
| `components/TimeCategoryIcon.tsx` (새) | `TimeModeIcon`(총알·번개·스톱워치·모래시계·해), `TimeControlChip` |
| `components/GameListItem.tsx` | 날짜 칸 · 판 · 게임 · cp loss 미터 · 블런더/실수 개수의 격자 행 |
| `components/LatestGameSpotlight.tsx` (새) | 맨 위 「가장 최근」 게임 |
| `components/OpeningHeader.tsx` (새) | 오프닝을 고르면 그 오프닝 머리판 (`useOpeningSummary`) |
| `components/GameFilters.tsx` | 결과·시간(아이콘 5개)·분석한 게임만·더 보기(플랫폼·상대 레이팅)와 「초기화」 |
| `components/GameLnb.tsx`, `hooks/useFolderEditing.tsx` (새) | 카드 없는 왼쪽 메뉴. 폴더 편집 상태를 훅으로 뺐다 |
| `utils/gameFilters.ts`, `utils/gameDisplay.ts` (새), `utils/outcome.ts`, `utils/moveNumber.ts` | 시간 버튼 ↔ `TimeCategory` 묶음, 결과 색·라벨, `getOwnerColor`, `formatMoveSequence` |

### 가져오기

| 파일 | 내용 |
|---|---|
| `components/ImportPage.tsx` | 왼쪽 설정 패널(플랫폼 카드 · 닉네임 · 「최근 N경기」 세그먼트 · 「기간 지정 (선택사항)」 펼침), 오른쪽 「가져온 게임」 칸. 확인 다이얼로그는 `<form>` 밖에 둔다(안에 두면 버튼이 폼을 제출한다) |
| `components/ImportedGameRow.tsx` (새) | 메인 행과 같은 모양의 작은 행 (`DateTile compact`) |
| `components/PgnImportForm.tsx` | 폼만 남기고, 결과 목록은 페이지 오른쪽 칸으로 옮겼다 |
| `hooks/useGameImport.ts` | 상태에 `noNewGames`. 0개로 끝나면 오류가 아니라 「새로 가져올 게임이 없습니다.」 안내 |

### 패치 노트

`PatchNotePage`·`PatchNoteLnb`·`PatchNoteArticle`·`PatchNoteBadges`·`PatchNoteMarkdown` — 모양만 바뀐다. 왼쪽 버전 목록은 `NAV_ITEM_*`, 개발자 코멘트는 옅은 보드 칸 색 상자, 확인 사항은 테두리 상자.

### 퍼즐 C

| 파일 | 내용 |
|---|---|
| `components/PuzzleThemeLnb.tsx` (새) | 「모든 퍼즐」(남은 수) · 「테마별」(남은 퍼즐 많은 순, 설명은 `title`) · 「완료한 테마」(`<details>`, 고른 테마가 거기 있거나 모두 풀었으면 펼침) · 「푼 퍼즐 포함」 스위치. 퍼즐이 없으면 「모든 퍼즐」만 |
| `components/PuzzlePage.tsx` | 왼쪽 테마 메뉴 + 본문. 제목은 고른 테마 이름, 오른쪽에 「N / 전체 완료」와 진행 막대(`role="progressbar"`). 좁은 화면에서는 「테마」 버튼으로 메뉴를 펼친다. 빈 상태·다 푼 상태 문구를 합니다체로 |
| `components/PuzzleSolver.tsx` | 패널 맨 위에 결과 머리(정답/실패 + 힌트 사용 + 테마 칩). 끝나면 그 아래 「내 실전과 비교」와 기보가 함께 스크롤된다 |
| `utils/puzzleCompare.ts` (새) | 실전에서 둔 수(SAN) 뒤 장면과 정답 첫 수(UCI) 뒤 장면. 둘 수 없는 수면 null이라 그 버튼을 숨긴다 |
| `components/PuzzleBoard.tsx`, `constants.ts`, `PuzzleMoveList`·`PuzzleAnalysis*`·`ThemeTag` | 틀린 수 벽돌색, 힌트는 출발 칸 세이지 테두리, ✓·✗ 표시는 `win`·`loss` 원 + 흰 테두리. 버튼은 `BTN_PRIMARY`·`BTN_SECONDARY` |
| `utils/puzzleThemes.ts` | 테마 설명 18개를 합니다체로 |

「내 실전과 비교」 동작:

- 두 버튼은 「실전에서 둔 수 6.d4」와 「정답 6.Nxf7」이다. 직접 풀었으면 「정답」 대신 「이번에 찾은 수」로 보인다(`aria-pressed`)
- 누르면 보드가 그 수를 둔 장면으로 바뀌고, 다시 누르면 지금 장면으로 돌아온다
- 「실전에서 둔 수」를 고르면 기보 제목이 「실전 기보」로 바뀌고 기보도 실전 수순(게임 수 + 실전 수)을 보여 준다
- ✓는 직접 찾은 정답에만 붙인다. 정답 보기로 본 수에는 붙이지 않는다(기존 규칙)
- 기보에서 수를 누르거나 ←/→를 누르면 지금 보고 있는 기보 안에서 움직인다
- 실전에서 찾은 퍼즐이면 머리에 「실전에서도 찾은 수입니다.」, 비교 칸에 「실전에서도 같은 수를 뒀습니다.」가 보인다

### 구현 중 정한 것

| 결정 | 이유 |
|---|---|
| 게임 목록 쿼리에 `placeholderData: keepPreviousData` | 필터를 바꿀 때마다 목록이 스피너로 비었다가 다시 차서 화면이 튀었다 |
| 왼쪽 메뉴 오프닝은 6개만 보이고 **더보기** | 오프닝이 수십 개라 폴더가 아래로 밀린다 |
| 다크 모드의 흑 킹에 밝은 윤곽선 (`KingIcon`) | 다크 면 위에서 검은 킹이 보이지 않았다 |
| 「새 게임 없음」을 오류가 아닌 상태로 (`noNewGames`) | 이어 가져오기(1.4.1)에서는 0개가 정상이다 |
| 퍼즐 보드·패널은 `xl`(1280px)부터 나란히 | 왼쪽 메뉴 236px가 생겨 `lg`에서는 보드가 너무 작아진다. 분석 보드도 같은 폭에서 바뀌게 맞췄다 |
| 퍼즐 결과는 머리만 고정하고 비교·기보를 함께 스크롤 | 비교 칸을 고정하면 1440px 화면에서도 기보 칸이 130px 남짓으로 줄었다 (시안과 같은 구조) |
| 좁은 화면 상단 메뉴: 로고 글자 숨김, 메뉴 줄바꿈 금지 | 390px에서 메뉴 글자가 한 글자씩 줄바꿈되고 설정 버튼이 화면 밖으로 나가 가로 스크롤이 생겼다 |

## 4. 검증 (2026-12-19)

| 단계 | 돌린 것 | 결과 |
|---|---|---|
| 백엔드 | `./gradlew test` 전체 (백엔드 구현 직후, 이후 백엔드 변경 없음) | 통과 |
| 프론트 | `npx vitest run` 전체 | 57개 파일, 547개 통과 |
| 타입·린트 | `npx tsc -b`, `npx eslint src` | 오류 0 |
| API (실서버) | `GET /api/games?timeCategory=BLITZ&timeCategory=BULLET&analyzed=true` 200, 응답 `finalFen` 있음 / `GET /api/games/openings/summary?openingFamily=Italian%20Game` 수순·전적·`avgAcpl` / 게임 없는 오프닝은 0과 null / `openingFamily` 없으면 400 | 기대대로 |
| 화면 (Playwright) | 메인 라이트·다크, 가져오기 다크(대기·기간 지정)·PGN 결과, 패치 노트 라이트, 퍼즐(풀이 중·힌트·정답 보기·직접 풀기·실전 수 비교·다크·1024px·390px·빈 상태·다 푼 상태) | 시안과 일치, 콘솔 오류 0 |

- 개발 DB에 퍼즐이 없어(퍼즐 생성은 네이티브 Stockfish 필요) 퍼즐 화면은 Playwright `page.route`로 `/api/puzzles/random`·`/themes` 응답을 흉내 내 확인했다. 풀이 기록(`/attempts`)도 204로 막아 DB에 남기지 않았다
- 잘못된 enum 쿼리가 500인 것은 `main`과 같아 이번 범위에서 고치지 않았다(위 계약 절 인용)
