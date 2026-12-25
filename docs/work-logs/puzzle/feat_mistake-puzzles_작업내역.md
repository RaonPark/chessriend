# 내 실수에서 배우기 퍼즐

## 요청

- 퍼즐 화면에 「전술 | 내 실수」 두 갈래를 둔다. 내 실수 퍼즐은 실전에서 내가 실수·블런더를 둔 장면에서, 그 수 대신 엔진 최선수를 찾는 퍼즐이다.
- 전술 퍼즐의 출제 규칙(`PuzzleRules`)은 건드리지 않는다. 내 실수 퍼즐은 자기 출제 규칙을 따로 둔다.
- 새 테이블이나 API 모양 변경은 계약 표로 확인받는다(`/feature-flow`).

## 조사 (2026-12-21~22, 저장소·DB 읽기만)

분석된 게임 23판, 저장된 분석은 모두 깊이 18이다.

| 항목 | 결과 |
|---|---|
| 내 블런더·실수 | 32개 (오프닝 7 · 미들게임 17 · 엔드게임 8). 부정확한 수까지 넣으면 71개 |
| 저장된 평가로 충분한가 | 아니다. `game_analyses`에는 수마다 앞뒤 평가와 분류만 있고, 최선수·후보 수·수순이 없다. 엔진을 다시 돌려야 한다 |
| 깊이 18 vs 깊게 (24장면, 깊이 24 이상 도달) | 최선수 같음 23/24. 실수 판정이 뒤집힘 2/24 |
| 깊이 30, 후보 5개 시간 (스레드 1, 부하 큰 맥) | 장면당 중앙값 약 160초, 최대 1050초. 29장면 중 22개만 깊이 30 도달 |
| 이미 진 장면 / 실수해도 크게 이기는 장면 | 0개 — 승률을 20%p 넘게 잃는 수는 승부가 팽팽한 구간에서만 나온다 |
| 상대 실수 직후 내가 또 실수 | 11/32, 그중 2개는 이미 같은 자리의 전술 퍼즐이 있다 |

## 시안

`docs/mockups/puzzle-mistakes-ui.html` — **A안**(왼쪽 메뉴 맨 위 「전술 | 내 실수」 세그먼트) 확정(2026-12-24).

| 정한 것 | 결정 |
|---|---|
| 정답 | 엔진 최선수 하나 |
| 최선수가 아닌 괜찮은 수 | 최선보다 승률 20%p 미만 손해면 실패로 치지 않는다. 「더 좋은 수가 있습니다」 한 줄을 띄우고 되돌려 다시 찾게 한다 |
| 실전에서 둔 수, 그 밖의 수 | 실패 |
| 판정 시점 | 퍼즐을 만들 때 미리 한다. 풀 때 엔진을 기다리지 않는다 |
| 결과 카드 | 「정답」/「실패」 머리, 정답 한 줄(수 + 평가, 백 기준), 「경기 보러 가기」, 기보, 버튼 3개. 실전·좋은 수 줄, 제목·설명 문구, 테마 없음 |
| 풀이 중 | 안내 문구 없음. 보드 위 제목·진행 바 없음 |
| 출제 제외 | 1·2순위 승률 차가 3%p 미만인 장면(사실상 동률) |
| 전술 퍼즐과 같은 장면 | 두 탭 모두에 낸다 |
| 부정확한 수(?!) | 내지 않는다 |
| 테마 | 붙이지 않는다. 대신 장면별(오프닝·미들게임·엔드게임) 필터 |
| 왼쪽 메뉴 | 모든 실수 / 종류별(블런더·실수) / 장면별(오프닝·미들게임·엔드게임), 「푼 퍼즐 포함」 |
| 전술 탭에서도 바꿀 것 | 「푼 퍼즐 포함」을 켰을 때 보드 위 안내 문구(「푼 퍼즐도 함께 나옵니다. …」)를 뺀다 |

## 계약

### 둘 곳

`game/` 안, `game/domain/puzzle/`. 게임 분석 없이는 의미가 없고 기존 퍼즐 테이블·풀이 기록·화면을 함께 쓴다. 장면 단계(`GamePhase`)는 게임 분석의 한 측면이라 `game/domain/analysis/`에 둔다.

### DB — `V12__add_mistake_puzzles.sql`

같은 `puzzles` 테이블에 종류(`mode`)를 더한다. 풀이 기록(`puzzle_attempts`)과 출제·기록 코드를 두 종류가 함께 쓴다.

| 대상 | 바꾸는 것 |
|---|---|
| `puzzles.mode` (새) | `VARCHAR(10) NOT NULL` — `TACTIC` \| `MISTAKE`. 기존 행은 `TACTIC`으로 채운 뒤 DEFAULT를 없앤다 |
| `puzzles.opponent_classification` | `NOT NULL`을 푼다. `MISTAKE`는 null |
| `puzzles.played_classification` (새) | `VARCHAR(20) NULL` — `MISTAKE`: 실전에서 둔 내 수의 분류 `mistake` \| `blunder` |
| `puzzles.phase` (새) | `VARCHAR(12) NULL` — `MISTAKE`: `OPENING` \| `MIDDLEGAME` \| `ENDGAME` |
| `puzzles.candidates` (새) | `JSONB NULL` — `MISTAKE`: 엔진 후보 5개 `[{move, cp, mate, grade}]`. 점수는 백 기준, `grade`는 `BEST` \| `GOOD` \| `BAD`. 판정을 생성 때 굳혀 둔다 |
| `puzzles.best_line` (새) | `TEXT NULL` — `MISTAKE`: 최선수부터 엔진 수순(UCI, 공백 구분, 최대 10수) |
| 유니크 키 | `(game_id, move_index)` → `(game_id, mode, move_index)` |
| `puzzle_generations.mode` (새) | `VARCHAR(10) NOT NULL`, 기존 행은 `TACTIC`. PK `game_id` → `(game_id, mode)`. 종류별로 생성 완료를 따로 표시해서, 이미 분석된 게임도 서버 시작 시 내 실수 퍼즐이 백필된다 |
| `puzzle_attempts` | 그대로 |

`MISTAKE` 행의 나머지 컬럼: `fen` = 내 실수 직전 장면, `move_index` = 내 실수의 ply, `last_move(_san)` = 상대의 직전 수(보드 강조용), `solution` = 최선수 한 수, `played_san` = 내 실수, `found_in_game` = false, `themes` = 빈 배열.

기존 데이터: 전술 퍼즐 2개와 풀이 기록은 ID 그대로 남는다.

### 출제 규칙 (`MISTAKE`)

| 항목 | 규칙 |
|---|---|
| 대상 | 저장된 분석에서 내 수의 분류가 `mistake`·`blunder`인 장면. 소유자 색을 모르는 게임은 건너뛴다 |
| 엔진 | 깊이 30, 후보 5개(MultiPV 5). 장면당 최대 5분, 넘으면 그때까지 계산한 깊이로 쓴다. 게임 분석 풀(2개)과 따로 퍼즐 생성 전용 Stockfish 프로세스 1개 |
| 제외 | 1·2순위 승률 차 3%p 미만 / 깊이 30에서 실전 수가 최선수 |
| 판정 | 1위 `BEST`. 최선보다 승률 20%p 미만 손해 `GOOD`. 나머지 `BAD`. 실전 수는 순위와 상관없이 `BAD` |
| 장면 단계 | 리체스 Divider 방식 — 게임을 첫 수부터 따라가며, 퀸·룩·마이너 기물이 합쳐 10개 이하이거나 뒷줄이 듬성하거나 섞임 점수가 150을 넘으면 미들게임, 6개 이하이면 엔드게임. 앞 단계로 돌아가지 않는다 |
| 생성 시점 | 분석이 저장되면 전술 퍼즐 다음에 같은 작업 큐로. 서버 시작 시 완료 표시가 없는 게임을 백필 |

### API

| 엔드포인트 | 요청 | 응답 (null 허용) | 에러 |
|---|---|---|---|
| `GET /api/puzzles/random` (바뀜) | 기존 `exclude`·`theme`·`includeSolved` + `mode`(`TACTIC` 기본 \| `MISTAKE`), `classification`(`mistake` \| `blunder`, `MISTAKE`만), `phase`(`OPENING` \| `MIDDLEGAME` \| `ENDGAME`, `MISTAKE`만) | `puzzle?`, `totalCount`, `remainingCount`. 수는 고른 종류·필터 기준 | 400 알 수 없는 `mode`·`classification`·`phase`, `TACTIC`에 `classification`·`phase`, `MISTAKE`에 `theme` |
| `GET /api/puzzles/themes` (뜻 바뀜) | 그대로 | 그대로. 수는 전술 퍼즐만 센다 | 그대로 |
| `GET /api/puzzles/mistake-counts` (새) | `X-Visitor-Id` 선택 | `totalCount`, `remainingCount`, `classifications: [{classification, count, remaining}]`(blunder, mistake 순), `phases: [{phase, count, remaining}]`(OPENING, MIDDLEGAME, ENDGAME 순, 없으면 0) | 400 잘못된 방문자 ID |
| `POST /api/puzzles/{id}/attempts` | 그대로 | 그대로 | 그대로 |

`PuzzleResponse` 필드:

| 필드 | `TACTIC` | `MISTAKE` |
|---|---|---|
| `mode` (새) | `TACTIC` | `MISTAKE` |
| `id`·`fen`·`color`·`moveIndex`·`moveNumber`·`history`·`game` | 그대로 | 같은 뜻. `fen`은 내 실수 직전 장면, `history`는 첫 수부터 상대의 직전 수까지 |
| `lastMove`·`lastMoveSan` | 상대의 실수 | 상대의 직전 수. 첫 수는 실수가 될 수 없어 늘 있다 |
| `opponentClassification` (null 허용으로 바뀜) | `mistake` \| `blunder` | null |
| `solution` | 정답 수열(홀수 길이) | 최선수 한 수 |
| `playedSan` | 실전에서 둔 수 | 내 실수 |
| `foundInGame` | 그대로 | 늘 false |
| `themes` | 그대로 | 늘 `[]` |
| `playedClassification` (새) | null | `mistake` \| `blunder` — 실전 수 칸 위 `?`·`??` |
| `phase` (새) | null | `OPENING` \| `MIDDLEGAME` \| `ENDGAME` |
| `goodMoves` (새) | `[]` | 「더 좋은 수가 있습니다」로 되돌릴 수(UCI) |
| `bestLine` (새) | `[]` | 최선수부터 엔진 수순(UCI, 최대 10수). 끝난 뒤 기보, 「경기 보러 가기」 변형선 |
| `answerEval` (새) | null | 최선수 평가 `{cp?, mate?}`, 백 기준. 결과 카드 숫자 |

풀이 판정(프론트): `solution[0]`이거나 체크메이트면 정답, `goodMoves`면 「더 좋은 수가 있습니다」 + 되돌림, 그 밖(실전 수 포함)은 실패. 기록은 기존 3종 그대로다. `GOOD`을 둔 것은 틀린 수가 아니라서, 그 뒤 정답을 찾으면 `SOLVED`다.

「경기 보러 가기」: 전술 퍼즐과 같은 주소 `/games/{id}?move={moveIndex − 1}&line={bestLine}`.

### 백엔드 ↔ 프론트 값

| 값 | 백엔드 | 프론트 |
|---|---|---|
| 퍼즐 종류 `TACTIC` \| `MISTAKE` | `PuzzleMode` enum | `features/puzzle/types/puzzle.ts` `PuzzleMode`. `Puzzle`은 `mode`로 나누는 유니온(`TacticPuzzle` \| `MistakePuzzle`) |
| 장면 단계 `OPENING` \| `MIDDLEGAME` \| `ENDGAME` | `GamePhase` enum | `GamePhase` + 라벨(오프닝·미들게임·엔드게임) |
| 내 수 분류 `mistake` \| `blunder` | `MoveClassifier` 문자열 | `MoveClassification`의 부분 집합 |
| 후보 판정 `BEST` \| `GOOD` \| `BAD` | DB 안에서만 쓴다 | 없음 (API로는 `goodMoves`만 나간다) |

`.claude/rules/be-fe-sync.md`의 "API로 나가는 enum" 행에 `PuzzleMode`·`GamePhase`를 더한다.

## 구현 — 백엔드

### What

| 레이어 | 파일 | 내용 |
|---|---|---|
| domain | `analysis/GamePhase.kt` | `GamePhase` enum, `GamePhaseDivider` — 리체스 scalachess `Divider` 이식(MIT, `NOTICE`·`THIRD_PARTY_NOTICES.txt`에 고지) |
| domain | `analysis/EngineLine.kt` | 엔진 후보 한 줄(`move`·`score`·`pv`)과 `CandidateAnalysis(lines, depth)` |
| domain | `puzzle/PuzzleMode.kt` | `TACTIC` / `MISTAKE` |
| domain | `puzzle/MistakePuzzleRules.kt` | 출제 대상(`blunder`·`mistake`), 후보 판정 `grade` → `BEST`·`GOOD`·`BAD`, 상수(후보 5개, 1·2순위 3%p, 괜찮은 수 20%p, 수순 10수) |
| domain | `puzzle/Puzzle.kt` | `mode`·`playedClassification`·`phase`·`candidates`·`bestLine` 추가, `opponentClassification` nullable. 종류별 불변식, `goodMoves`·`answer` |
| domain | `puzzle/PuzzleAttempt.kt` | 출제 범위 `PuzzleScope(mode, theme, classification, phase)` — 종류에 맞지 않는 필터는 생성 시 거부. `PuzzleFilter`가 범위를 품는다. `MistakePuzzleCounts` |
| port | `out/CandidateEngine.kt`, `in/GenerateMistakePuzzlesUseCase.kt` | 깊은 후보 평가 포트, 내 실수 퍼즐 생성 유스케이스 |
| port | `out/PuzzleRepository.kt`, `in/GetPuzzleUseCase.kt` | `replaceForGame`·`findGameIdsPendingGeneration`에 종류, `count(scope)`, `countMistakes` |
| application | `GenerateMistakePuzzlesService.kt` | 내 실수 직전 장면 → 후보 평가 → 판정 → 단계 → `replaceForGame(MISTAKE)` |
| application | `PuzzleGenerationWorker.kt` | 종류마다 큐(`Lane`)를 따로 두고, 예약은 두 큐에 모두, 백필은 종류별 |
| application | `GetPuzzleService.kt` | `countMistakes` — 분류(블런더·실수)·단계(오프닝·미들게임·엔드게임) 칸을 0으로 채워 순서 고정 |
| adapter/engine | `UciParser.kt`, `EngineProcess.kt`, `UciStockfishProcess.kt` | MultiPV 수순 파싱(`extractCandidates`), `analyzeLines`. 평가·후보 탐색이 같은 `search`를 쓰게 정리 |
| adapter/engine | `StockfishCandidateEngineAdapter.kt` | `CandidateEngine` 구현 — 분석 풀과 따로인 프로세스 1개, 처음 쓸 때 띄움, 오류 시 버리고 다시 띄움. 설정 `chess.puzzle.mistake.*` |
| adapter/persistence | `PuzzlePersistenceAdapter.kt` | 종류별 삭제·UPSERT·생성 표시, 범위 조건, `countMistakes`, `candidates` JSONB 읽기·쓰기 |
| adapter/web | `PuzzleController.kt`, `PuzzleResponse.kt` | `mode`·`classification`·`phase` 쿼리(400 검증), `GET /mistake-counts`, 응답 새 필드 |
| config | `application.yml` | `chess.puzzle.mistake`(depth 30, multi-pv 5, max-time-ms 300000, threads 1, hash-mb 256) |

### Why

| 결정 | 이유 |
|---|---|
| 전용 엔진 프로세스 1개 | 장면마다 몇 분 걸리는 깊이 30 평가가 분석 풀(2개)을 잡고 있으면 "분석하기"가 막힌다 |
| 워커 큐를 종류별로 | 한 큐면 내 실수 생성(게임당 수십 분)이 끝날 때까지 다음 게임의 전술 퍼즐이 기다린다 |
| 시간 상한에 걸리면 마지막으로 다 끝난 깊이 | 깊이마다 순위가 따로 갱신돼서, 덜 끝난 깊이를 섞으면 순위가 어긋난다 |
| 판정을 생성 때 굳혀 `candidates` JSONB에 | 풀 때 엔진을 기다리지 않는다(사용자 결정). 후보는 퍼즐에 딸린 값이라 별도 테이블 없이 한 행에 |
| `PuzzleScope`로 종류·필터 묶기 | 전술에 단계, 내 실수에 테마처럼 맞지 않는 조합을 도메인에서 막고, 저장소 조건을 한 곳에서 만든다 |
| 첫 수(인덱스 0)는 제외 | 직전 상대 수가 없어 보드 강조·기보 시작점이 없다. 첫 수가 실수 분류를 받는 일도 사실상 없다 |

## 구현 — 프론트

### What

| 파일 (`frontend/src/features/puzzle/`) | 내용 |
|---|---|
| `types/puzzle.ts` | `PuzzleMode`·`GamePhase`·`MistakeClassification`·`PuzzleEval`, `mode`로 나누는 `TacticPuzzle \| MistakePuzzle`, `MistakeCountsResponse`, `MistakeFilter` |
| `utils/mistakeFilters.ts` (새) | 종류·분류·장면 라벨(`Record`)과 고른 메뉴 → 요청 파라미터 |
| `api/puzzleApi.ts`·`queryKeys.ts`·`queries.ts`·`mutations.ts` | `mode`(전술이면 안 보냄)·`classification`·`phase`, `fetchMistakeCounts`·`useMistakeCounts`(내 실수 탭에서만 요청). random 키를 조건 객체로. 기록 뒤 테마 수·내 실수 수를 함께 다시 받음 |
| `components/PuzzleModeSegment.tsx` (새) | 「전술 \| 내 실수」 세그먼트. 넓은 화면은 왼쪽 메뉴 위, 좁은 화면(`md` 미만)은 본문 위 |
| `components/PuzzleMistakeLnb.tsx` (새) | 모든 실수 / 종류별(블런더·실수) / 장면별(오프닝·미들게임·엔드게임) / 푼 퍼즐 포함. 0개 항목은 숨김, 다 풀면 ✓ |
| `components/PuzzlePage.tsx` | 종류 상태, 내 실수 탭은 제목·진행 바 없음, 빈 상태·다 푼 상태. 전술 탭의 「푼 퍼즐도 함께 나옵니다. 안 푼 퍼즐만 풀기」 삭제 |
| `components/PuzzleSolver.tsx` | 내 실수 판정·칸 표시·머리 줄, 결과 카드(정답 한 줄 + 경기 보러 가기 + 기보) |
| `components/PuzzleBoard.tsx` | 칸 표시 `decent`(흰 바탕 ✓)·`mistake`(?)·`blunder`(??) |
| `components/PuzzleMoveList.tsx` | 상대 분류가 없을 수 있게, 실전 수 칸에 기호, `startAtEnd` |
| `components/PuzzleAnalysis.tsx`·`PuzzleAnalysisMoveList.tsx` | 내 실수는 `bestLine`으로 분석 |
| `utils/puzzleSession.ts` | `goodMoves`, `good` 단계(`betterMoveExists`·`revertGood`). 괜찮은 수는 실패로 치지 않음 |
| `utils/puzzleTimeline.ts`·`gameLink.ts` | 기보 칸 `played`·`tried`, `mistakeAnswerLine`. 링크 `line`에 `bestLine` |

풀이 흐름: 정답(`solution[0]` 또는 메이트) → 정답 / `goodMoves` → 「더 좋은 수가 있습니다」 + 0.9초 뒤 되돌림(문구는 다음 수까지 남음) / 그 밖(실전 수 포함) → 실패.

### 시안과 다른 점

| 항목 | 시안 | 구현 | 이유 |
|---|---|---|---|
| 결과 카드 스크롤 | 정답 줄과 기보가 함께 스크롤 | 정답 줄 고정, 기보만 스크롤하고 처음엔 맨 끝 | 긴 게임에서 `1.e4`부터 보여 정답 수순이 화면 밖이었다 |
| 「더 좋은 수가 있습니다」 | — | 다음 수를 둘 때까지 남김 | 되돌림(0.9초)만으로는 읽기 어렵다 |
| 힌트 사용 칩 | — | 내 실수 결과 머리에서 뺌(기록은 보냄) | 머리는 정답/실패만 |
| 좁은 화면 기준 | 1099px | `md`(768px) | 앱의 기존 기준. 메뉴 안 세그먼트는 숨겨 두 개가 보이지 않게 |
| 왼쪽 메뉴 0개 항목 | 늘 5개 | 0개는 숨김 | 전술 테마 메뉴와 같게 |
| 다 푼 상태(분류를 골랐을 때) | 없음 | 「이 분류의 실수를 모두 풀었습니다.」 | 전술의 「이 테마의 퍼즐을…」과 짝 |

## 검증

| 항목 | 결과 |
|---|---|
| 백엔드 `./gradlew test` | 678개 통과, 4개 건너뜀(실엔진 테스트, 환경변수 없을 때) |
| 새 백엔드 테스트 | `GamePhaseDividerTest` 6, `MistakePuzzleRulesTest` 9, `PuzzleTest` 내 실수 7, `UciParserCandidatesTest` 6, `GenerateMistakePuzzlesServiceTest` 9, `GetPuzzleServiceTest` 1, `PuzzleGenerationWorkerTest` 2, `PuzzlePersistenceAdapterTest$Mistakes` 6 + 생성 표시 1, `PuzzleControllerTest` 5 |
| 프론트 `pnpm test:run` | 전체 604개 통과(퍼즐 115개, 새로 31개). `lint`·`build` 통과 |
| 실서버 (워크트리 백엔드 :8082 + 프론트 :5174, 개발 DB) | 시작 백필이 25게임을 내 실수 큐에 넣고 전용 Stockfish(MultiPV 5)가 떴다. 첫 게임 2문제가 약 6분 반 만에 저장 |
| 실서버 화면 (1440px) | 전술 탭(안내 문구 삭제 확인) → 내 실수 빈 상태 → 퍼즐: 괜찮은 수(Bh5) 「더 좋은 수가 있습니다」+되돌림 → 최선수(Be6) 정답·정답 한 줄 `16...Be6 −0.1`·엔진 수순 기보 → 다른 퍼즐에서 실전 수(Nb4) 실패 → 다 푼 상태. 남은 수·✓ 갱신 확인 |
| 경기 보러 가기 | `/games/{id}?move=30&line=g4e6,…` → 복기 화면 16.f3 장면, 변형선 16...Be6 … 21.b5 |
| 좁은 화면 (760px) | 세그먼트가 본문 위, 「분류」 버튼, 다 푼 상태 |
| 콘솔 | 오류·경고 0 |
| API | `mode=MISTAKE&theme=FORK` → 400 |

검증용으로 띄운 서버는 끝낸 뒤 내렸다. 백필은 첫 게임까지만 돌아서 나머지 24게임은 생성 표시가 없다 → 새 코드로 서버를 켜면 이어서 만든다.

## 마무리

- 패치 노트 `docs/patch-notes/2026-12-25_mistake-puzzles.md` (1.6.0, 개발자 코멘트는 사용자가 쓴 말)
- 용어집: 퍼즐 종류(**전술**·**내 실수**), 내 실수 메뉴(**모든 실수**·**종류별**·**장면별**·**분류**), 게임 단계(오프닝·미들게임·엔드게임), 「더 좋은 수가 있습니다」
- 문서: `src/README.md`(API·V12), 패키지 README 4개, `frontend/README.md`, `docs/architecture.md`, `docs/guide.md`(내 실수 퍼즐 절), 루트 `README.md` 한 줄, `be-fe-sync.md`, `NOTICE`·`THIRD_PARTY_NOTICES.txt`(Divider MIT)
- 개발 DB에는 V12가 적용돼 있어서, 옛 코드로 띄운 서버는 새 퍼즐을 저장하지 못한다(`puzzles.mode` NOT NULL). 새 코드로 다시 켜야 한다
