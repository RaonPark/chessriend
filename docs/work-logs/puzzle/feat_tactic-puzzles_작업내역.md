# 전술 퍼즐 (내 게임에서 생성 · 테마 분류 · 테마 골라 풀기 · 풀이 기록)

> **이후 변경 (fix/promotion-choice)**: 아래의 "승급은 퀸으로 자동 처리", "승급 기물은 정답의 것을 쓴다"는 당시 기록이다. 지금은 기물을 고르고, 고른 기물까지 정답과 같아야 정답이다(체크메이트면 어떤 기물이든 정답). [`fix_promotion-choice_작업내역.md`](../review/fix_promotion-choice_작업내역.md)

## What
- **전술 퍼즐 생성**
  - 분석한 내 게임에서 **상대가 mistake/blunder를 둔 직후 내 차례**인 장면을 리체스 방식 퍼즐로 만든다.
  - 분석 저장 직후 백그라운드에서 자동 생성한다.
  - 서버를 시작하면 이미 분석된 게임도 백필한다.
- **퍼즐 화면** (`/puzzles`, 상단 메뉴 "퍼즐")
  - 무작위로 출제하고, 수 판정·상대 자동 응수·힌트·정답 보기·건너뛰기를 지원한다.
  - 풀고 나면 실전에서 찾았는지/놓쳤는지, 정답 수순, 전술 테마를 공개하고, 원본 게임 링크를 보여 준다.
- **전술 테마 18종 자동 분류**
  - 엔진은 테마를 모르므로 정답 라인을 보드에서 재생하며 규칙으로 판정한다.
  - 규칙은 리체스 lichess-puzzler `cook.py`를 이식했고, 추크츠방은 엔진 널 무브 비교로 판정한다.
- **테마 골라 풀기**: 테마 칩(안 푼 퍼즐 수 표시)을 누르면 그 테마 퍼즐만 낸다.
- **풀이 기록** (2차 작업, 아래 「2차」 섹션)
  - 브라우저 익명 방문자 ID 별로 결과를 서버에 기록하고, 한 번 결과가 난 퍼즐은 다시 내지 않는다.
  - 다 풀면 완료 안내 + "푼 퍼즐 다시 풀기"를 보여 준다.
- **한 번에 풀어야 정답** (리체스 방식): 첫 오답에서 실패로 확정한다. 힌트는 허용하되 "힌트 사용" 배지를 단다.
- **퍼즐 UI 개편**
  - 페이지 제목·설명을 없앴다.
  - 퍼즐 순간까지의 게임 기보를 표시하고, 풀고 나면 수를 눌러(또는 ←/→) 지난 포지션을 볼 수 있다.
  - 테마 태그에 마우스를 올리면 설명 툴팁이 뜬다.
- **테마 설명 원고** `docs/puzzle-themes.md`: 사용자가 새 설명을 채울 표(판정 기준·현재 설명 포함).
- **복기 화면 `?move=N`**: 지정한 수에서 연다. 퍼즐의 "원본 게임에서 보기"가 이 기능을 쓴다.
- **버그 수정**
  - 증상: 수를 두고 나면 이동 가능 점·링이 있던 칸이 색을 잃었다.
  - 원인: `background` 단축 속성.
  - 수정: `backgroundImage`로 바꿨다. 복기 보드와 공용 코드다.

## Why
- 핵심 철학은 "내 게임이니까 더 애정을 가질 수 있게"다.
  - 남의 퍼즐보다 내가 실제로 앉아 있던 자리를 다시 마주하는 편이 학습 효과가 크다.
- 실전에서 기회를 **잡은** 장면도 함께 저장한다.
  - "찾은 수 / 놓친 수" 배지로 내 전술 감각을 돌아볼 수 있다.
- 엔진은 최선수만 알려 주고 "이게 포크"라는 정보는 주지 않는다.
  - 테마별로 연습하려면 판정기가 따로 필요하다.
- 내 실수(수비하다 놓친 장면)는 전술 퍼즐이 아니다.
  - 다음 브랜치 "내 실수에서 배우기"의 몫이다 (메모리: 퍼즐 로드맵).

## 설계 결정
| 항목 | 결정 | 이유 |
|---|---|---|
| 출제 장면 | 상대 mistake/blunder 직후 내 차례 | 전술 기회는 상대 실수에서 생긴다. 내 실수는 별도 모드 |
| 유리 조건 | 최선수 시 내 승률 ≥ 70% (약 +2.3) | "이길 수 있는 수"여야 퍼즐이 된다 |
| 유일수 | 1·2순위 Win% 차 ≥ 20%p (`MoveClassifier.ONLY_MIN_WIN_GAP`, Mistake 기준과 같음). 1수 메이트는 예외 | 정답이 여러 개면 퍼즐이 아니다. 메이트는 어떤 메이트든 정답 처리 |
| 이어가기 | 상대 최선 응수 뒤 내 차례가 또 유일수면 연장, 내 수 최대 3개, 항상 내 수로 끝 | 리체스 퍼즐 구조 |
| 생성 시점 | 분석 저장 직후 `Channel` 큐 + 단일 코루틴 워커 | 엔진을 더 돌려야 해서 분석 응답을 막지 않는다. 엔진 풀 과점유 방지 |
| 백필 | `ApplicationReadyEvent`에서 생성 표시 없는 분석 게임을 예약. `puzzle_generations`에 0개도 기록 | 기존 게임 지원 + 재시작마다 재처리 방지 |
| 저장 | 게임 단위로 통째로 교체(`replaceForGame`), FK `ON DELETE CASCADE` | 재분석 시 일관성 유지, 게임 삭제 시 함께 삭제 |
| 정답 표기 | 공백 구분 UCI (`e2e4 e7e5 …`) | 리체스 퍼즐 DB 관례. 승급 표기가 모호하지 않다 |
| 테마 저장 | `VARCHAR(30)[]` + `:theme = ANY(themes)` | 퍼즐당 테마가 여러 개. 조인 테이블 없이 필터·`unnest` 집계 가능 |
| 테마 판정 위치 | `port/out/PuzzleThemeTagger` → `adapter/out/chess/ChesslibPuzzleThemeTagger` | 보드 기하는 chesslib가 필요하므로 도메인 밖. 도메인은 enum만 안다 |
| 유인 vs 디코이 | 하나로 합침 ("유인(디코이)") | 같은 전술의 두 이름 (사용자 결정) |
| 테마 공개 시점 | 풀고 나서 공개 + 테마 칩으로 골라 풀기 | 미리 보이면 답을 알려 주는 셈 (사용자 결정) |
| 판정 성향 | 보수적 (놓치는 테마는 있어도 엉뚱한 테마는 붙이지 않음) | 잘못된 테마가 더 해롭다 |
| 추크츠방 | 내 수 직후 상대 합법 수 ≤ 15이고 체크가 아닐 때만, 실제 차례 vs 널 무브를 엔진으로 비교해 상대 승률 +15%p 이상 | 보드 모양만으로 알 수 없다. 리체스 기준(0.3/2) |
| 엔드게임 테마 | 이번엔 제외, 별도 축으로 나중에 | 오퍼지션·루세나·필리도르 등은 전술 테마와 성격이 다르다 (메모리: 퍼즐 로드맵) |
| 풀이 기록 주체 | 브라우저 익명 UUID(localStorage) + `X-Visitor-Id` 헤더 + 서버 `puzzle_attempts` | 로그인이 없어도 "푼 퍼즐 안 나오기"가 필요하다. 서버에 두면 정답률 같은 통계로 넓히기 쉽고, 로그인이 생기면 ID 를 계정에 묶으면 된다 (사용자 결정) |
| "푼 퍼즐" 기준 | 결과가 난 퍼즐 전부 (정답·실패·정답 보기) | 실패한 퍼즐도 같은 브라우저에 다시 내지 않는다. 다 풀면 "다시 풀기"로 돌아갈 수 있다 (사용자 결정) |
| 정답 판정 | 한 번에 풀어야 정답. 첫 오답 = 실패지만 계속 찾을 수 있다. 힌트는 정답 인정 + "힌트 사용" 표시 | 리체스 방식 (사용자 결정) |
| 기록 시점 | 결과가 **정해지는 순간** 한 번 (첫 오답이면 그 즉시 FAILED) | 틀리고 바로 건너뛰어도 기록이 남아야 한다. 서버도 첫 기록만 남긴다(`ON CONFLICT DO NOTHING`) |
| 재생성 시 ID | `ON CONFLICT (game_id, move_index) DO UPDATE` 로 같은 수의 퍼즐 ID 유지 | 예전엔 지우고 다시 넣어 ID 가 바뀌었다. 그러면 재분석할 때마다 풀이 기록이 CASCADE 로 사라진다 |
| 기보 | 게임 첫 수부터 상대 실수까지 + 퍼즐에서 둔 수. 풀기 전엔 표시만, 풀고 나면 클릭·←/→ | 일반 복기처럼 흐름을 보여 준다. 풀기 전 클릭을 막아 미리 수를 눌러 보는 걸 막는다 (사용자 결정) |

## 백엔드

### 도메인 (`game/domain/puzzle/`, 신규)
- `Puzzle.kt`: 시작 FEN, 상대 실수(UCI·SAN·분류), 정답 UCI 라인, 실전 수, `foundInGame`, `themes`, `moveIndex`(실전 내 수의 ply)
- `PuzzleRules.kt` (순수 함수)
  - `isOpportunity`, `isFoundInGame`, `canStart`, `canContinue`
  - `isMateInOne`, `isUniqueBest`, `moverWin`, `isZugzwang`
- `PuzzleTheme.kt`: 테마 enum 18개. 선언 순서가 곧 표시 순서다.
- `PuzzleWithGame.kt`: 출제 화면용 (퍼즐 + 출처 게임)
- `Game.kt`: `ownerColor()` — 소유자 이름으로 내 색을 판별한다. 모르면 null이고, 그 게임은 퍼즐 0개다.

### 포트
- in
  - `GeneratePuzzlesUseCase`
  - `SchedulePuzzleGenerationUseCase`
  - `GetPuzzleUseCase` (`getRandom(excludeId, theme)`, `count(theme)`, `countByTheme()`)
- out
  - `PuzzleRepository`
  - `PuzzleThemeTagger` (`tag`, `zugzwangProbes` → `ZugzwangProbe(fen, passedFen)`)
  - `ChessRules`: `applyUci(fen, uci)`, `isGameOver(fen)` 추가

### 애플리케이션
- `GeneratePuzzlesService`
  1. 소유자 색을 확인한다.
  2. 분석에서 상대 실수를 찾는다.
  3. `buildSolution`: 엔진 평가 → 상대 응수 → 유일수 연장.
  4. 테마 = tagger + `hasZugzwang` → `replaceForGame`.
  - `canStart`에서 탈락한 후보는 DEBUG 로그에 남긴다 (`puzzle candidate rejected: fen=… bestWin=… secondWin=…`).
- `PuzzleGenerationWorker`
  - `Channel` 큐를 쓰고, 대기 중인 중복 예약은 무시한다.
  - 한 게임이 실패해도 계속 진행한다.
  - 백필(`chess.puzzle.backfill-on-startup`, 기본 true)을 맡는다.
  - 종료 시 정리한다(`DisposableBean`).
- `GetPuzzleService`
  - 직전 퍼즐을 제외하고 무작위로 고른다. 그 퍼즐뿐이면 그대로 낸다(같은 테마 안에서).
  - 테마별 수를 세고, 없는 테마는 0으로 채운다.
- `RunGameAnalysisService` / `SaveGameAnalysisService`: 분석 저장 직후 `schedule(gameId)`를 호출한다.

### 어댑터
- `in/web/PuzzleController.kt`
  - `GET /api/puzzles/random?exclude=&theme=`
    - 테마 이름은 대소문자를 무시한다. 알 수 없는 테마는 400이다.
    - 퍼즐이 없으면 `puzzle: null`과 200을 반환한다.
  - `GET /api/puzzles/themes`
- `in/web/PuzzleResponse.kt`
  - `RandomPuzzleResponse`, `PuzzleResponse`(테마는 선언 순서 이름 배열), `PuzzleGameResponse`
  - `PuzzleThemeCountsResponse`
- `out/persistence/PuzzlePersistenceAdapter.kt`
  - jOOQ로 SQL을 만들고 `DatabaseClient`로 실행한다.
  - 테마 필터는 `DSL.val(name).eq(DSL.any(PUZZLES.THEMES))`, 테마별 수는 `unnest` + group by로 구한다.
  - 모르는 테마 이름은 무시한다(enum 변경 대비).
- `out/chess/ChesslibPuzzleThemeTagger.kt` + `PuzzleLine.kt`
  - `PuzzleLine`: 라인(상대 실수 + 정답)의 수·보드 복사본. 잡힌 기물(앙파상 포함), 승급·캐슬링 여부를 담는다.
  - `Geometry`
    - 공격자, 지켜짐(X-ray 수비 포함), 매달림
    - 더 싼 기물에 잡힘, 나쁜 자리
    - 절대 핀 줄, 갇힘, 물질 차
  - 테마 규칙 요약:
    | 테마 | 판정 |
    |---|---|
    | 체크메이트 | 라인 끝이 메이트 |
    | 더블 체크 | 내 수로 두 기물이 동시에 체크 |
    | 디스커버드 체크 | 방금 움직인 기물이 아닌 기물이 체크 (캐슬링 제외) |
    | 디스커버드 어택 | 디스커버드 체크이거나, 비켜선 줄로 다음 내 수에서 원거리 기물이 잡음 |
    | 포크 | 킹 아닌 기물이 안전한 자리에서 폰 아닌 목표 둘 이상을 노림 (마지막 내 수 제외) |
    | 지켜지지 않은 기물 | 첫 수가 안 지켜진 기물을 잡고, 되잡기 교환이 아니며, 이득이 유지됨 |
    | 절대 핀 | 킹에 핀된 상대 기물이 도망칠 수 없거나, 핀 때문에 내 기물을 못 잡음 |
    | 상대 핀 | (직접 정의) 원거리 기물 → 상대 기물 → 더 비싼 기물. 핀으로 그대로 잃거나 핀된 기물을 따냄 |
    | 스큐어 | 공격받은 비싼 기물이 비키자 그 뒤 기물을 잡음 |
    | X-ray | 내가 잡고 → 상대가 되잡고 → 상대 기물 너머에서 내가 다시 잡음 |
    | 기물 트래핑 | 잡은 기물이 직전에 갇혀 있었음 |
    | 유인(디코이) | 희생한 칸으로 킹·퀸·룩을 끌어들인 뒤 그 칸을 공격 |
    | 디플렉션 | 희생이나 체크로 수비 기물이 지키던 칸을 떠나게 한 뒤 그 칸에서 잡음 |
    | 정리 희생 | 칸이나 줄을 비우고 다음 수에 원거리 기물이 그 칸·줄을 씀 |
    | 간섭 | 수비 줄 사이에 끼어든 기물 때문에 안 지켜진 기물을 잡음 |
    | 사잇수 | 바로 되잡지 않고 다른 수를 먼저 둔 뒤 되잡음 |
    | 조용한 수 | 마지막이 아닌 내 수가 체크·잡기·새 공격·전진 폰·킹 수가 아님 |
    | 추크츠방 | 엔진 널 무브 비교 (`zugzwangProbes` → `PuzzleRules.isZugzwang`) |
- `out/chess/ChesslibAdapter.kt`: `applyUci`, `isGameOver`

### DB (`V9__create_puzzles.sql`)
- `puzzles` 테이블
  - 컬럼: `game_id` FK CASCADE, `move_index`, `color`, `fen`, `last_move(_san)`, `opponent_classification`, `solution`, `played_san`, `found_in_game`, `themes VARCHAR(30)[]`
  - 제약: `UNIQUE(game_id, move_index)`
- `puzzle_generations`: 게임별 생성 완료 표시 (`puzzle_count`, `generated_at`)
- 이 브랜치에서 추가된 마이그레이션이라 V9 하나에 테마 컬럼까지 담았다(로컬 DB만 재마이그레이션함).

### 설정
- `chess.puzzle.backfill-on-startup`: 기본 true. 테스트 프로필(`application-test.yml`)은 false다.

## 프론트엔드 (`src/features/puzzle/`, 신규)

### 사용 흐름
1. 상단 메뉴 **퍼즐**을 누르면 `/puzzles`로 이동한다.
   - 퍼즐이 없으면 "아직 퍼즐이 없어요"와 함께 내 게임 보러 가기를 안내한다.
2. 위쪽 **테마 칩**에서 "전체"나 특정 테마를 고른다.
   - 칩은 퍼즐이 있는 테마만 보이고, 개수를 함께 표시한다.
3. 보드에서 수를 둔다.
   - 정답이면 상대가 0.45초 뒤 자동으로 응수한다.
   - 오답이면 빨간 칸을 표시하고 0.7초 뒤 되돌린다.
4. **힌트**는 움직일 기물 칸에 초록 테두리를 표시한다. **정답 보기**는 0.65초 간격으로 정답을 재생한다. **건너뛰기**는 다음 퍼즐로 넘어간다.
5. 끝나면 결과 패널과 함께 **다음 퍼즐 / 다시 풀기 / 원본 게임에서 보기 →**(`/games/{id}?move={상대 실수 ply}`)가 나온다.
   - 결과 패널: 실전에서 찾은/놓친 수 배지, 실전 수, 정답 수순, 전술 테마 + 설명

### 컴포넌트
- `PuzzlePage`
  - 상태: `theme`, `seq`(다음 퍼즐마다 +1), `exclude`(방금 퍼즐 id)
  - 테마 칩 `ThemeChips`는 `role=group` "테마 골라 풀기"이고, 각 칩은 `aria-pressed`를 단다.
  - 로딩/오류(다시 시도)/퍼즐 없음/고른 테마에 퍼즐 없음("전체 퍼즐 풀기")을 모두 처리한다.
  - 같은 퍼즐이 다시 나와도 처음부터 시작하도록 `PuzzleSolver`에 `` key=`${id}-${seq}` ``를 준다.
- `PuzzleSolver`
  - `useReducer(puzzleReducer)`로 상태를 관리하고, 단계별 타이머(상대 응수·되돌리기·정답 재생)를 `useEffect`로 돌린다.
  - `PuzzleContext`: "백/흑으로 두세요", 상대의 실수(`42.Rxb2??`), 게임 정보(애칭·상대·레이팅·시간 분류·날짜)
  - `PuzzleStatus`: `role=status`. 진행 문구와, 내 수가 둘 이상이면 "내 수 n/m"을 보인다.
  - `PuzzleResult`: 풀고 나서 공개한다. 테마가 없으면 "판정된 전술 테마가 없어요"를 보인다.
- `PuzzleBoard`
  - react-chessboard 래퍼로, 클릭·드래그로 두고 승급은 퀸으로 자동 처리한다.
  - 둘 수 있는 칸은 `game/utils/moveHints`를 공용으로 쓴다.
  - 강조 스타일:
    - 직전 수: amber 배경
    - 틀린 수: red 배경
    - 힌트: emerald inset 테두리 (`boxShadow`라 배경색과 겹쳐도 보인다)

### 유틸·API
- `utils/puzzleSession.ts` (순수)
  - 단계: `playing` / `opponent` / `wrong` / `solved` / `revealing` / `revealed`
  - 액션: `move` / `opponentReply` / `revertWrong` / `hint` / `reveal` / `revealStep` / `reset`
  - 판정 규칙:
    - 출발·도착 칸이 맞으면 정답이고, 승급 기물은 정답의 것을 쓴다.
    - 어떤 체크메이트든 정답으로 본다.
    - 불법 수는 무시한다.
  - 헬퍼: `solutionToSan`, `hintSquare`, `playerProgress`, `isFinished`
- `utils/puzzleThemes.ts`: 한글 이름과 한 줄 설명. 체크메이트는 `themeLabel`로 "N수 메이트"가 된다.
- `utils/puzzleFormat.ts`
  - `formatLine(startPly, sans)`: `2.Nc7+ Ke7 3.Nxa8`처럼 표기한다. 첫 수가 흑이면 `42...`를 붙인다.
  - `formatPlayedDate`: 대국 날짜 표기
- `api/`
  - `fetchRandomPuzzle({exclude, theme})`, `fetchPuzzleThemes()`
  - `useRandomPuzzle`: `staleTime: Infinity`, 창 포커스 시 재요청 끔. 푸는 중에 퍼즐이 바뀌지 않게 하려는 것이다.
  - `usePuzzleThemes`
  - 쿼리키: `puzzleKeys.random(theme, seq)`, `puzzleKeys.themes()`

### 다른 곳 변경
- `app/router.tsx`: `puzzles` 라우트를 추가했다.
- `app/Layout.tsx`: 네비게이션에 "퍼즐"을 추가했다.
- `GameDetailPage.tsx`
  - `?move=N`을 읽는다(`parseMoveParam`, 정수만 허용).
  - 읽은 값을 `GameViewer`에 `initialMoveIndex`로 넘기고, `GameViewer`는 수를 불러온 뒤 그 수로 이동한다.
- `game/utils/moveHints.ts`: 점·링을 `background` 대신 `backgroundImage`로 표시한다.
  - 원인: React는 단축 속성을 지울 때 칸의 `backgroundColor`까지 지운다. 그래서 콘솔 경고("Removing a style property during rerender (background)…")가 뜨고 칸 색이 빠졌다.
- `test/mocks/fixtures.ts`: `createPuzzle`, `createPuzzleThemeCounts`

## 테스트
- 백엔드
  - `ChesslibPuzzleThemeTaggerTest` 33건
    - 실제 포지션으로 테마별 양성·음성을 확인한다.
    - 테스트 헬퍼가 라인 합법성을 검사해, 음성 테스트가 불법 라인으로 우연히 통과하지 않게 했다.
  - 도메인: `PuzzleRulesTest` 24건(추크츠방 4건 포함), `PuzzleTest` 4건
  - 애플리케이션
    - `GeneratePuzzlesServiceTest` 12건 (테마 3건 포함)
    - `PuzzleGenerationWorkerTest` 5건
    - `GetPuzzleServiceTest` 6건
  - 어댑터
    - `PuzzlePersistenceAdapterTest` 15건 (Testcontainers. 테마 저장·필터·집계 4건 포함)
    - `PuzzleControllerTest` 7건
  - 기존 테스트 보강: `ChesslibAdapterTest`(`applyUci`/`isGameOver`), `GameTest`(`ownerColor`), `RunGameAnalysisServiceTest`/`SaveGameAnalysisServiceTest`(퍼즐 예약)
- 프론트
  - `puzzleSession.test.ts` 14건, `puzzleFormat.test.ts` 3건, `puzzleApi.test.ts` 2건
  - `PuzzlePage.test.tsx` 7건
    - react-chessboard는 대역으로 바꿨다. jsdom에서 칸 크기를 못 재 포지션 전환 때 throw하기 때문이다.
  - `GameDetailPageMoveParam.test.tsx` 2건
  - `moveHints.test.ts`: `background` 단축 속성을 쓰지 않는지 확인하는 회귀 테스트 1건

## 검증
- 백엔드 `./gradlew test` 통과
- 프론트 `pnpm test` 361건, `pnpm lint`, `pnpm build` 통과
- 실제 데이터 E2E: 임시 서버 8082/5174를 띄워 확인했다. 사용자의 8081/5173은 건드리지 않았다.
  - 생성 결과: 분석된 게임 12판 → 상대 실수 후보 약 15개 → **퍼즐 4개**
    - 탈락 사유 ① 승률 부족 5개 (52~68%)
    - 탈락 사유 ② 유일수 아님 6개 (1·2순위 차 0.3~18.2%p. 17.6·18.2%p 두 개는 기준 20%p에 근접)
  - 테마 판정: 4개 모두 맞게 붙었다.
    | 정답 라인 | 판정된 테마 | 비고 |
    |---|---|---|
    | `d3f5` | 지켜지지 않은 기물 | |
    | `c5b5 d6c6 b5b7` | 디스커버드 체크 + 디스커버드 어택 | |
    | `f8g7 f6e6 g7b2` | 스큐어 | |
    | `c1g5` | 지켜지지 않은 기물 | 실전에서 찾은 수 |
  - Playwright로 확인한 것 (스크린샷: `docs/test-screenshots/tactic-puzzles/`, gitignore 대상)
    - 첫 화면과 테마 칩이 보인다.
    - 오답은 빨간 칸으로 표시된 뒤 되돌아간다.
    - 정답이면 "정답! (1번 틀림)"과 결과 패널이 나온다.
    - 흑 퍼즐은 보드가 뒤집혀 보인다.
    - 연속 퍼즐에서 상대가 자동으로 응수하고, "내 수 1/2"로 진행된다.
    - 힌트 칸에 테두리가 표시되고, 결과에 "정답! (힌트 사용)"이 나온다.
    - "원본 게임에서 보기"가 `?move=82`로 42. Rxb2 장면을 연다.
    - 테마 칩 필터와 다크 모드가 정상이다.
    - 칸 색 버그를 고친 뒤 칸 색이 유지되고, 콘솔 경고·오류가 0건이다.

## 2차 — 풀이 기록 · 한 번에 풀기 · 퍼즐 UI 개편

### 요청
- "이미 한 번 푼 퍼즐은 안 나와야 한다. 지금은 security 가 없지만 anonymous user 여도 다시 나오면 안 된다."
  - 결정: 브라우저 익명 ID + 서버 기록. 결과가 난 퍼즐 전부를 푼 것으로 친다. 다 풀면 완료 안내 + 다시 풀기 버튼. 이번 브랜치에 포함.
- "전술 퍼즐 제목·설명을 없애고, '정답! 한 번에 풀었어요'도 필요 없다. 무조건 한 번에 풀어야 정답이다. 퍼즐 순간까지 수순을 표시하고, 테마 태그에 호버하면 설명을 띄워 달라. 테마 설명은 md 파일로 만들어 주면 내가 옆에 새로 쓰겠다."
  - 결정: 틀리면 실패로 기록하고 계속 찾기(리체스 방식). 힌트를 쓰면 "힌트 사용" 표시. 기보 표시 + 풀고 나서 수 눌러 보기.

### 백엔드
- **DB** `V10__create_puzzle_attempts.sql`: `puzzle_attempts(visitor_id UUID, puzzle_id → puzzles ON DELETE CASCADE, outcome, hint_used, attempted_at)`, PK `(visitor_id, puzzle_id)`, `puzzle_id` 인덱스. jOOQ 코드를 다시 생성했다.
- **도메인**
  - `VisitorId`(UUID 값 객체, 표준 형식만 허용)
  - `puzzle/PuzzleAttempt.kt`: `PuzzleAttempt`, `PuzzleOutcome { SOLVED, FAILED, REVEALED }`, `PuzzleCount(total, remaining)`, `PuzzleFilter(theme, excludeId, unsolvedBy)`
- **포트**
  - in: `GetPuzzleUseCase`가 `getRandom(filter)`·`count(theme, visitorId)`·`countByTheme(visitorId)`로 바뀌었다. `RecordPuzzleAttemptUseCase.record(attempt)`를 추가했다.
  - out: `PuzzleRepository`(`findRandom(filter)`, `existsById`, `PuzzleCount` 반환), `PuzzleAttemptRepository.recordFirst(attempt): Boolean`
- **애플리케이션**
  - `GetPuzzleService`: 직전 퍼즐밖에 없으면 `excludeId`만 풀고 테마·안 푼 조건은 유지한다(예전엔 조건을 통째로 풀 위험이 있었다).
  - `RecordPuzzleAttemptService`: 퍼즐이 없으면 `PuzzleNotFoundException`(404), 있으면 첫 기록만 남긴다.
- **어댑터**
  - `PuzzlePersistenceAdapter`
    - `replaceForGame`: 남길 수(`move_index`)에 없는 퍼즐만 지우고 나머지는 UPSERT 한다. 같은 수의 퍼즐 ID 가 유지된다.
    - 안 푼 퍼즐: `NOT EXISTS (SELECT 1 FROM puzzle_attempts WHERE puzzle_id = puzzles.id AND visitor_id = ?)`
    - 안 푼 수: `count(*) FILTER (WHERE NOT EXISTS ...)` — 전체 수와 한 번에 센다.
    - `recordFirst`: `INSERT ... SELECT ... FROM puzzles WHERE id = ? ON CONFLICT DO NOTHING` (없는 퍼즐이면 0행)
    - **`bindQuery` 수정**: 인라인 파라미터(`selectOne()`의 `1`)까지 바인딩해 자리 수가 어긋나던 문제(`IndexOutOfBoundsException` → `IncorrectResultSizeDataAccessException`)를 고쳤다. 인라인 값은 건너뛴다.
  - `PuzzleController`
    - `X-Visitor-Id` 헤더(없어도 되고, 형식이 틀리면 400)
    - `GET /random?includeSolved=` — 헤더가 있고 `includeSolved=false`면 푼 퍼즐 제외
    - `GET /themes` — 전체·안 푼 수
    - `POST /{id}/attempts` — 204. 헤더 필수(400), 모르는 outcome 400, 없는 퍼즐 404
  - `PuzzleResponse`: `remainingCount`, 테마별 `remaining`, `history`(퍼즐 순간까지 게임 수순 SAN), `PuzzleAttemptRequest`
- `shared/exception`: `PuzzleNotFoundException`

### 프론트엔드
- `shared/api/visitorId.ts` (신규)
  - localStorage `chessriend-visitor-id`에 UUID 를 만들어 두고, `visitorHeaders()`로 `X-Visitor-Id`를 붙인다.
  - 저장값이 UUID 가 아니면 새로 만들고, localStorage 를 못 쓰면 그 탭에서만 메모리 ID 를 쓴다.
  - `crypto.randomUUID`가 없는 http 배포 환경에선 `getRandomValues`로 v4 UUID 를 만든다.
- `api/`: `fetchRandomPuzzle({..., includeSolved})`, `recordPuzzleAttempt(id, {outcome, hintUsed})`, `useRecordPuzzleAttempt`(성공하면 테마 수를 다시 받는다), 쿼리키 `random(theme, includeSolved, seq)`
- `utils/puzzleSession.ts`
  - `mistakes`(틀린 횟수) → `failed`(한 번이라도 틀렸는지). 실제로 둔 수 `played`(UCI)를 추가했다. 메이트 대안 수는 정답 수가 아니라 실제 둔 수로 남긴다.
  - `outcomeOf(state)`: 틀린 적 있음 → FAILED, 안 틀리고 정답 보기 → REVEALED, 안 틀리고 풀기 → SOLVED(힌트 허용), 진행 중 → null
- `utils/puzzleTimeline.ts` (신규)
  - `buildTimeline({history, fen, lastMove, played})`: 게임 수순을 시작 포지션부터 재생해 수마다 FEN·출발/도착 칸을 붙인다. 퍼즐에서 둔 수는 퍼즐 FEN 부터 이어 붙인다.
  - 재생이 실패하면(이상한 PGN 등) 그 뒤 게임 수는 FEN 없이 표시만 하고, 상대의 실수는 항상 퍼즐 FEN·`lastMove`로 둔다.
  - `stepPly(timeline, ply, ±1)`: FEN 있는 수만 건너 이동한다.
- `components/PuzzleMoveList.tsx` (신규)
  - 2열 기보(`aria-label="기보"`, 최대 높이 + 스크롤). 상대의 실수에 기보 기호(`?`/`??`), 퍼즐에서 둔 수는 amber 굵게 표시한다.
  - 보는 수를 강조하고 자동 스크롤한다. `onSelect`가 있을 때(풀고 난 뒤)만 수가 버튼이 된다(포커스 링 amber).
- `components/ThemeTag.tsx` (신규)
  - 테마 태그 버튼. 마우스를 올리거나 포커스하면 설명 툴팁(`role="tooltip"`)을 띄운다.
  - 툴팁은 화면 밖으로 나가지 않게 위/아래·왼/오른쪽을 고른다(`CpLossHelp`와 같은 방식).
- `components/PuzzleSolver.tsx`
  - `onResult(outcome, hintUsed)`: 결과가 처음 정해지는 순간 한 번만 부른다.
  - 상태 문구:
    - 실패 후 진행 중: "실패 — 그래도 정답을 찾아보세요."
    - 실패 후 정답에 도달: "실패 — 정답은 찾았지만 한 번에 풀지 못했어요."
    - 정답 보기: "실패 — 정답을 확인했어요. …"
    - 한 번에 풀면 "정답!"만 표시한다. "한 번에 풀었어요"·"(1번 틀림)" 같은 문구는 없앴다.
  - 힌트를 쓰면 상태 바에 emerald "힌트 사용" 배지를 단다.
  - 기보: 풀기 전엔 표시만. 풀고 나면 수 클릭·←/→ 키로 지난 포지션을 본다(입력칸·다이얼로그에 포커스가 있으면 무시). 지난 포지션을 볼 땐 틀린 수·힌트 강조를 숨긴다. "다시 풀기"를 누르면 현재 포지션으로 돌아간다.
  - 결과 패널의 테마는 `ThemeTag` 칩이고, 줄글 설명은 없앴다(툴팁으로 이동).
- `components/PuzzlePage.tsx`
  - 페이지 제목·설명을 없앴다.
  - 칩 숫자 = 안 푼 퍼즐 수
  - `includeSolved` 상태
    - 테마를 바꾸면 해제된다.
    - 켜져 있으면 "푼 퍼즐도 함께 나와요. [안 푼 퍼즐만 풀기]"를 보인다.
  - `AllSolved`: "모든 퍼즐을 풀었어요" / "{테마} 퍼즐을 모두 풀었어요"
    - 버튼: "푼 퍼즐 다시 풀기"
    - 버튼: "전체 퍼즐 풀기" — 테마를 골랐고 다른 테마에 남았을 때만
    - 버튼: "내 게임 보러 가기"
  - 결과가 나면 `recordAttempt.mutate`
- `test/mocks/fixtures.ts`: `createPuzzle`에 `history`, `createPuzzleThemeCounts(total, counts, solved?)`

### 테스트 (2차에서 추가·변경)
- 백엔드
  - `PuzzlePersistenceAdapterTest`: 재생성 시 ID 유지, 풀이 기록 6건(방문자별 제외·첫 기록만·없는 퍼즐·안 푼 수·테마별 안 푼 수·퍼즐 삭제 시 CASCADE)
  - `GetPuzzleServiceTest`: 필터 기반으로 다시 썼다(직전 퍼즐 폴백이 테마·안 푼 조건을 유지하는지 포함).
  - `RecordPuzzleAttemptServiceTest` 2건, `VisitorIdTest` 2건
  - `PuzzleControllerTest`: 방문자 제외, `includeSolved`, 잘못된 방문자 400, 테마별 안 푼 수, `history`, POST 204·헤더 없음 400·모르는 outcome 400·없는 퍼즐 404
- 프론트
  - `puzzleSession.test.ts` 17건: `failed`/`played`/`outcomeOf` (틀린 뒤 정답 = FAILED, 힌트 + 정답 = SOLVED, 틀린 뒤 정답 보기 = FAILED, 안 틀리고 정답 보기 = REVEALED)
  - `puzzleTimeline.test.ts` 4건 (신규): 실제 수순 재생, 퍼즐 수 이어 붙이기, 재생 실패 시 처리, `stepPly`
  - `visitorId.test.ts` 5건 (신규): 저장·재사용, 잘못된 저장값, localStorage 차단, 헤더, `randomUUID` 없을 때
  - `puzzleApi.test.ts` 3건: 쿼리(`includeSolved`)·방문자 헤더, 안 푼 수, 결과 POST
  - `PuzzlePage.test.tsx` 11건
    - 제목 없음
    - 기보 표시와 방문자 헤더
    - 정답 보기 → REVEALED 를 한 번 기록
    - 테마 태그 호버 툴팁
    - 풀고 나서 기보 클릭·→ 키 이동
    - 칩 = 안 푼 수
    - 다 풀었음 → 다시 풀기 → 안 푼 퍼즐만 풀기

### 검증 (2차)
- 백엔드 `./gradlew test`, 프론트 `pnpm test` 378건·`tsc -b`·`pnpm lint`·`pnpm build` 통과
- Playwright (임시 서버 8082/5174, 사용자 8081/5173은 건드리지 않음. 스크린샷 `docs/test-screenshots/tactic-puzzles/09~13`)
  | 확인 | 결과 |
  |---|---|
  | 제목·설명 없이 칩 → 보드·기보(1수부터 `38.Kd6??`까지) | PASS |
  | 첫 오답 → "실패 — 그래도 정답을 찾아보세요.", DB 에 그 즉시 `FAILED` 1행 | PASS |
  | 힌트 → "힌트 사용" 배지, 끝까지 풀면 "실패 — 정답은 찾았지만 …" + 기보에 `Rb5+ Kc6 Rxb7` 이어 붙음 | PASS |
  | 칩 숫자가 기록 직후 줄어듦(전체 4 → 3, 해당 테마 1 → 0) | PASS |
  | 풀고 나서 기보 `36...Rxd5` 클릭 → → 키 → `37.Kc6` 포지션(백 킹 c6) | PASS |
  | 테마 태그 호버 → 설명 툴팁 | PASS |
  | 같은 방문자로 API 출제·기록 반복 → 4개가 한 번씩만 나오고 `remaining 0`, 중복 기록은 첫 결과(FAILED) 유지 | PASS |
  | 새로고침 → "모든 퍼즐을 풀었어요" → "푼 퍼즐 다시 풀기" → 퍼즐 + "푼 퍼즐도 함께 나와요." (다크 모드) | PASS |
  | 콘솔 경고·오류 | 0건 |
  - 확인용으로 남긴 풀이 기록(Playwright 브라우저 방문자 4행)은 로컬 DB 에서 지웠다.
- 발견해 고친 것: 기보 수 버튼을 클릭하면 브라우저 기본 포커스 테두리(파란색)가 보였다 → amber `focus-visible` 링으로 바꿨다.

## 3차 — 퍼즐 UI B안 (보드 + 패널)

### 요청
- 퍼즐 화면이 마음에 들지 않아 시안 5개를 HTML 로 받아 고르기로 했다. 시안에서 뺄 것:
  - "흑으로 두세요" — 내 색이 아래에 오면 충분하다.
  - 테마 칩(디스커버드 체크 0 …) — 필요 없다.
  - "최선의 수를 찾아보세요" — 필요 없다.
- B안(사이드 패널)을 골랐다. 틀렸을 때 "실패 — 계속 찾아볼 수 있어요"가 아니라 **"실패"만** 보이게.
- 이어서 실패 카드의 텍스트 정렬이 맞지 않는다는 피드백 → 정렬도 맞춘다.

### 시안
- `docs/mockups/puzzle-ui.html` — A~E 5안을 한 파일에. 주소 해시(`#B-wrong` 등)로 안과 상태(풀이 중·틀림·힌트·정답·실패)를 바꿔 본다.
  - 실제 기물 그림을 쓰려고 react-chessboard 기물 SVG 를 뽑아 넣었다.

### 프론트엔드 변경

| 파일 | 변경 |
|---|---|
| `components/PuzzleSolver.tsx` | B안으로 다시 짰다. 왼쪽 보드, 오른쪽 패널 하나. 패널은 위에서부터 헤더 → 기보 → 실패 줄 / 결과 카드 → 버튼 순서 |
| `components/PuzzleBoard.tsx` | `marker` prop 추가. `squareRenderer`로 그 칸 오른쪽 위에 ✓(emerald)/✗(red) 원형 배지를 그린다 |
| `components/PuzzleMoveList.tsx` | 테두리를 없애고 패널 안에 끼워 넣었다(`className`). 스크롤은 기보 상자 안에서만 하고, 영역이 줄어도 다시 맞춘다 |
| `components/PuzzleIcons.tsx` (신규) | 힌트·눈·건너뛰기·다시·다음·체크·엑스 선 아이콘 (`currentColor`) |
| `components/PuzzlePage.tsx` | 테마 칩과 "이 테마의 퍼즐이 없어요" 분기를 지웠다. 퍼즐은 늘 `theme: null` 로 받는다 |
| `components/ThemeTag.tsx` | 툴팁에 `pointer-events-none` |

패널 헤더:
- "vs 상대 (레이팅)" 한 줄, 그 아래 "닉네임 · 시간 분류 · 날짜".
- 오른쪽에 "힌트 사용" 배지와 진행 점(`role="img"`, "내 수 n/m", 내 수가 2개 이상일 때만).

버튼:
- 풀이 중: [힌트] [정답 보기] [⏭ 건너뛰기(아이콘만, `aria-label`)]
- 끝난 뒤: [다시 풀기] [다음 퍼즐]

보드 칸 표시(`markerOf`):
- 틀린 수(`wrong`) → 도착 칸 ✗
- 내가 둔 맞는 수(`opponent`·`solved`) → 도착 칸 ✓
- 정답 보기로 재생한 수, 지난 포지션을 볼 때 → 표시 없음

지운 것:
- 내 색 안내("백/흑으로 두세요")와 상대의 실수 문장.
- 진행 문구("최선의 수를 찾아보세요." 등)와 화면 밖 상태 문구.
- 테마 칩.

### 설계 결정

| 결정 | 이유 |
|---|---|
| 패널 높이 = 보드 높이 (lg 이상: `grid-cols-[minmax(0,640px)_340px]`, 패널 감싸개 `relative` + 패널 `lg:absolute lg:inset-0`) | 기보가 길어도 패널이 보드보다 길어지지 않고, 기보만 스크롤된다. 좁은 화면은 세로로 쌓고 기보를 `max-h-64`로 자른다 |
| 패널에 `overflow-hidden`을 걸지 않음 | 결과 카드의 테마 툴팁이 패널 밖으로 넘쳐도 잘리지 않게 |
| 실패 문구는 "실패"만 | 사용자 요청. 보드와 버튼이 그대로라 계속 둘 수 있다는 건 화면에서 알 수 있다 |
| 결과 카드: 아이콘은 왼쪽 칸, 나머지 글자는 모두 오른쪽 한 열 | 수정 전에는 카드 왼쪽 기준 글자 시작점이 정답/실패 52px · 실전 배지 24px · 정답 수순 16px · 테마 26px · 링크 16px 로 들쭉날쭉했다. 수정 후 모두 51px |
| "실전에서 찾은/놓친 수"를 배지에서 색 글자로 | 배지 안쪽 여백만큼 글자가 밀려 열이 어긋났다. 테마 태그는 눌러서 설명을 보는 버튼이라 알약 모양을 두고, 알약 바깥 테두리를 열에 맞췄다 |
| 실패 줄과 결과 카드가 같은 아이콘(`OutcomeIcon`, 24px)·간격(`gap-2.5`)·글자 크기를 쓴다 | 전에는 아이콘이 24px → 28px 로 커지면서, 결과 카드로 바뀔 때 "실패" 글자가 옆으로 움직였다 |
| 테마 칩 제거, 테마 API는 남김 | 시안 요청에서 빼기로 했다. `GET /api/puzzles/themes`, `theme` 파라미터, `usePuzzleThemes` 는 나중에 다시 쓸 수 있게 둔다 |
| 기보 스크롤: `scrollIntoView` 대신 기보 상자의 `scrollTop`, `ResizeObserver`로 다시 맞춤 | 실패 줄이나 결과 카드가 붙으면 기보 영역이 줄어 현재 수가 가려졌다. `scrollIntoView`는 좁은 화면에서 페이지까지 스크롤한다 |
| 툴팁 `pointer-events-none` | 툴팁이 떠 있으면 그 아래 "다음 퍼즐" 버튼을 덮어 클릭이 안 됐다 (Playwright 에서 발견) |
| ✓/✗ 는 `squareRenderer`로 그림 | react-chessboard 는 칸 안에 요소를 넣을 방법이 이것뿐이다. 기본 칸 div 를 대신하므로 `width/height 100%`와 `squareStyles[square]`를 직접 다시 넣는다 |

### 테스트
- `PuzzlePage.test.tsx`를 B안에 맞춰 다시 썼다 (11개).
  - 보드 대역은 받은 옵션을 남겨 두고 `onPieceDrop`으로 실제 수를 둔다. 방향은 `data-orientation`, 칸 표시는 보드 래퍼의 `data-marker`로 확인한다.
- 시나리오:
  - 패널(vs 상대, 내 수 0/2, 기보 `1.Nd5Ke8??`). 내 색 안내·진행 문구·테마 칩·`theme` 파라미터는 없다.
  - 흑 퍼즐이면 흑이 아래.
  - 틀린 수 `d5f6` → `bad:f6`, 패널 상태가 정확히 "실패", 그 즉시 FAILED 기록. 되돌린 뒤 표시가 사라져도 실패는 남는다.
  - 힌트 → 버튼 비활성 + "힌트 사용". `d5c7` → `good:c7` → 상대 응수 뒤 표시 사라짐·1/2 → `c7a8` → 결과 "정답" + "힌트 사용", SOLVED(hintUsed) 기록.
  - 정답 보기 → 결과 "실패", 재생한 수엔 표시 없음, 실전 수·정답 수순·원본 게임 링크, REVEALED 기록.
  - 테마 툴팁, 기보 클릭·`→`, 건너뛰기(`exclude`).
  - 퍼즐 없음, 다 풀었음 → 다시 풀기, 오류.
- 프론트 전체 41파일 378개 통과. `tsc -b` · `lint` · `build` 통과.

### 검증 (3차)
- 임시 백엔드 8082 + vite 5174 (로컬 DB 공유). 사용자가 띄운 8081/5173 은 건드리지 않았다.
- 스크린샷: `docs/test-screenshots/tactic-puzzles/14~22`

  | 시나리오 | 결과 |
  |---|---|
  | 1440×900: 보드와 패널 높이가 같다(둘 다 640px). 흑 퍼즐은 흑이 아래 | PASS |
  | 틀린 수 → 그 칸 빨간 ✗(`bad:a4`). 되돌리면 표시가 사라지고, 패널엔 "실패"만 | PASS |
  | 맞는 수 → ✓(`good:b5`). 상대 응수 뒤 표시가 사라지고 진행 "내 수 1/2" | PASS |
  | 끝까지 → 결과 카드(실패 · 실전에서 놓친 수 · 정답 수순 · 테마 2개 · 원본 게임) + 다시 풀기/다음 퍼즐 | PASS |
  | 테마 태그 포커스 → 툴팁이 패널 밖으로 넘쳐도 잘리지 않음. 툴팁이 떠 있어도 "다음 퍼즐" 클릭됨 | PASS (수정 후) |
  | 결과 카드 글자 시작점이 모두 51px. 실패 줄 → 결과 카드 전환 때 "실패" 위치 그대로 | PASS (수정 후) |
  | 실패 줄·결과 카드가 붙어도 기보의 현재 수가 보임 | PASS (수정 후) |
  | 다크 모드: 실패 줄·결과 카드 | PASS |
  | 390×844: 보드 위·패널 아래, 첫 로드 때 페이지가 스크롤되지 않음 | PASS |
  | 콘솔 경고·오류 | 0건 |
  - 확인용으로 남긴 풀이 기록(Playwright 브라우저 방문자 4행)은 로컬 DB 에서 지웠다.

## 후속
- **테마 설명 교체**: 사용자가 `docs/puzzle-themes.md`의 "새 설명" 칸을 채우면 `utils/puzzleThemes.ts`에 반영한다.
- **출제 비율 조정 검토**
  - 지금 기준(유일수 20%p·승률 70%)은 엄격해 게임 3판에 퍼즐 1개꼴로 나온다.
  - 유일수 기준을 리체스 수준(약 15%p)으로 낮추면 근접 탈락 2개가 들어온다.
  - 사용자와 상의해 정한다.
- **엔드게임 테마**: 별도 축으로 나중에 정리한다 (오퍼지션, 루세나, 필리도르, 7랭크 폰, 룩/퀸 엔드게임 승·무).
- **다음 브랜치**: "내 실수에서 배우기" — 내가 실수한 장면에서 뒀어야 할 수를 퍼즐로 낸다.
- 풀이 기록은 쌓이지만 아직 통계(정답률·테마별 성적) 화면은 없다. `puzzle_attempts`로 바로 만들 수 있다.
- 로그인이 생기면 방문자 ID 를 계정에 묶어 기록을 옮긴다.

## 문서
- `docs/patch-notes/2026-12-07_tactic-puzzles.md`: 게임 패치 노트 형식의 사용자용 변경 안내 (신규, 2차: 풀이 기록·한 번에 풀기·기보·툴팁, 3차: 보드 + 패널·✓/✗ 표시, 테마 칩 항목 제거)
- `docs/puzzle-themes.md`: 테마별 표시 이름·판정 기준·현재 설명 + 사용자가 채울 "새 설명" 칸 (신규)
- `docs/architecture.md`: 프론트 `features/puzzle/` 구조, "분석 후 전술 퍼즐 생성" 흐름 예시, 퍼즐 API·방문자 단위 풀이 기록
- `README.md`: 사용 가이드 "5단계 — 전술 퍼즐 풀기" (화면 구성·✓/✗·한 번에 풀기·힌트 사용·기보·푼 퍼즐 안 나옴. 테마 칩 안내는 3차에서 뺐다)
- `frontend/README.md`: 디렉터리 구조, 라우팅(`/puzzles`, `?move=`), 전술 퍼즐 섹션(`PuzzleSolver` B안·`PuzzleBoard` marker·`PuzzleIcons`·`PuzzleMoveList`·`ThemeTag`·`puzzleTimeline`), `visitorId`, `moveHints` 주의점
- `docs/mockups/puzzle-ui.html`: 퍼즐 UI 시안 5개 (3차, 신규)
- 백엔드 계층 README(`domain`/`port`/`application`/`adapter`) + `shared/README.md`: 퍼즐 구성요소와 생성 흐름, 풀이 기록(`VisitorId`·`PuzzleAttempt`·`RecordPuzzleAttemptUseCase`·`PuzzleAttemptRepository`), UPSERT, `bindQuery` 인라인 파라미터, `PuzzleNotFoundException`
