# 퍼즐 생성 규칙을 리체스 퍼즐 생성기 기준으로 옮기기

## 증상
- **어디서**: 퍼즐 생성(`GeneratePuzzlesService`, `PuzzleRules`) → 퍼즐 화면
- **무엇을 하면**: 게임을 분석하면 상대 실수 직후 장면으로 퍼즐이 자동으로 만들어진다.
- **기대**: 리체스 퍼즐 생성기(lichess-puzzler `generator/generator.py`)와 같은 기준으로 퍼즐을 고르고 끝낸다.
- **실제**: 유일수 기준이 리체스보다 느슨했고(우리 20%p, 리체스 35%p), 시작·이어가기·메이트 규칙도 달랐다.
  - 예: vs trikss(1223) 퍼즐 `Rxg5 Qf6 Bxe4`. 첫 수 Rxg5 +2.43과 2순위 Qh2 0.00의 승률 차가 21%p라서 리체스 기준이면 나오지 않는 퍼즐이다.
  - 같은 퍼즐이 Bxe4에서 끝난 것은 규칙대로다. …dxe4 뒤 Qh3(+4.15)와 Qh7+(+2.22)가 모두 좋아서(12.8%p) 끝났다. 리체스도 똑같이 끝낸다.

## 원인
- `PuzzleRules`가 리체스 생성기를 "본떠" 만들어졌지만 수치와 구조를 그대로 옮기지 않았다.
  - 유일수: `MoveClassifier.ONLY_MIN_WIN_GAP`(20%p)를 썼다. 리체스는 `win_chances` 차 0.7, 승률로 35%p다.
  - 시작: 최선수 승률 ≥ 70%만 봤다. 리체스는 상대 수로 승률이 오른 폭, 기물 점수, 직전 평가를 함께 본다.
  - 이어가기: 내 수 최대 3개로 잘랐다. 리체스는 유일수인 동안 계속하고, 도중에 +2 아래로 떨어지면 퍼즐을 버린다.
  - 메이트: 1수 메이트면 무조건 유일수로 쳤다. 리체스는 메이트 퍼즐을 따로 다루고(`cook_mate`), 1수 메이트도 메이트가 아닌 최선수가 이기고 있으면 유일수로 치지 않는다.
- `feat_tactic-puzzles_작업내역.md` 후속 항목의 "유일수 기준을 리체스 수준(약 15%p)으로 낮추면"은 잘못 안 것이다. 15%p는 추크츠방 상수(0.3/2)이고, 리체스 유일수 기준은 35%p로 우리보다 엄격하다.

## 수정

### 옮긴 규칙 (lichess-puzzler 커밋 `1ed2a18`, 2025-03-01)

리체스 `win_chances`는 −1..1, 우리 승률은 0..100이다. `win_chances` 차 d는 승률 50·d %p다.

| 리체스 | 이전 | 이후 |
|---|---|---|
| `analyze_position`: 이미 기물로 앞서 있으면 제외 | 없음 | `startKind` — `materialDiff > 0` 제외 |
| 상대 수 직전 평가가 +3 초과면 제외(15수 안 메이트는 예외) | 없음 | 같음 |
| 14수 안 메이트(`score > Mate(15)`)면 메이트 퍼즐 | 1수 메이트만 예외로 인정 | `PuzzleKind.MATE` |
| 평가 ≥ +2이고 승률이 30%p 넘게 오르면 우세 퍼즐. +4 미만이면 기물로 뒤진 장면만 | 최선수 승률 ≥ 70% | `PuzzleKind.ADVANTAGE` |
| `is_valid_attack`: 1·2순위 승률 차 > 35%p, 2순위 없으면(강제 수) 유일 | ≥ 20%p | 같음(`isValidAttack`) |
| `is_valid_mate_in_one`: 메이트가 아닌 최선수 ≤ 80%. 1수 메이트가 여럿이면 메이트가 아닌 수 중 최선을 따로 평가 | 1수 메이트는 무조건 유일 | 같음. 따로 평가는 UCI `searchmoves`(`evaluateAmong`) |
| `cook_mate`: 내 차례마다 유일수 + 15수 안 메이트 유지, 아니면 버림. 메이트로 끝 | 없음 | `mateLine` |
| `cook_advantage`: 유일수인 동안 계속, 내 평가 < +2면 버림, 정답 수순이 반복되면 버림 | 내 수 최대 3개 | `advantageLine`(수 제한 없음) |
| 끝 다듬기: 상대 수로 끝나거나 마지막 내 수가 강제 수면 잘라냄, 1수짜리 버림 | 1수 허용 | `finishAdvantageLine` |
| `analyze_game`: 게임에서 반복된 장면부터 되돌릴 수 없는 수까지 제외 | 없음 | `repeatedPositions` |
| 킹·룩이 제자리인데 캐슬링 권한이 없는 장면 제외 | 없음 | `ChessRules.hasMaximumCastlingRights` |

### 옮기지 않은 것

| 리체스 | 이유 |
|---|---|
| 엔진 깊이 50·30초·2,500만 노드 | 서버 부담. 분석 깊이(18)를 그대로 쓴다 |
| 엔드게임 테이블베이스(`TbChecker`) | 없음 |
| 게임 수준(레이팅·시간) 티어: 1500 이하·1분 이하 게임 제외, 낮은 수준은 1수 메이트·내 수 2개 퍼즐 버림 | 수백만 판에서 양을 줄이는 장치다. 옮기면 1200대 게임에서 퍼즐이 하나도 안 나온다. 사용자와 정함 — 가장 높은 수준처럼 1수 메이트와 내 수 2개 퍼즐을 허용한다 |
| 한 게임에 퍼즐 하나, 양쪽 색 모두 | 우리는 내 쪽만, 상대 실수마다 낸다. 그래서 후보를 "상대 mistake/blunder 직후"로 두는 기존 조건은 남겼다. 이 조건이 없으면 같은 메이트 수순의 매 수가 퍼즐로 겹친다 |
| 다른 게임의 같은 장면 중복 제거(`is_seen_pos`) | 범위 밖 |

우리가 더한 안전장치 두 가지가 있다.
- 우세 퍼즐 도중 내 수로 메이트가 되면 거기서 끝낸다. 리체스는 메이트된 장면을 엔진에 넣어 예외가 난다.
- 메이트 퍼즐이 내 수 15개를 넘기면 버린다. 리체스는 재귀 한도에 맡긴다.

### 코드
- `domain/puzzle/PuzzleRules.kt`: 다시 썼다.
  - 상수: `MIN_ADVANTAGE_CP`(200), `CLEAR_ADVANTAGE_CP`(400), `ALREADY_WINNING_CP`(300), `MATE_SOON`(15), `MIN_OPPORTUNITY_JUMP`(30), `MIN_UNIQUE_GAP`(35, 이전 `MoveClassifier.ONLY_MIN_WIN_GAP` 참조를 끊음), `MATE_IN_ONE_MAX_OTHER_WIN`(80)
  - 함수: `startKind`, `isValidAttack`, `hasSeveralMatesInOne`, `keepsAdvantage`, `keepsMate`, `finishAdvantageLine`, `repeatedPositions`, `isRepetition`
  - 지운 것: `MAX_PLAYER_MOVES`, `MIN_ADVANTAGE_WIN`, `canStart`, `canContinue`, `isUniqueBest`, `isMateInOne`
  - 점수 비교는 리체스 `Score` 순서(내가 메이트 > 모든 cp > 내가 메이트당함)를 따르도록 `isAtLeast`/`isAbove`/`isMateWithin`을 따로 뒀다. `evalToCp`의 10000−n 표현에 기대지 않는다.
  - 같은 장면 비교는 FEN 앞 4필드(배치·차례·캐슬링·앙파상 칸)로 한다. 되돌릴 수 없는 수는 50수 카운터가 0이 되거나 캐슬링 권한이 바뀐 수로 본다. python-chess의 "앙파상을 포기한 수"는 보지 않는다. 그 장면은 폰 두 칸 전진 직후라 앞 장면과 같을 수 없다.
- `domain/puzzle/PuzzleKind.kt`(새 파일): `MATE` / `ADVANTAGE`
- `domain/puzzle/SolutionStep.kt`(새 파일): 우세 퍼즐 수순의 한 수와 강제 수 여부
- `application/GeneratePuzzlesService.kt`: `buildSolution`을 `mateLine`·`advantageLine`으로 나눴다. 후보마다 반복 장면 → 캐슬링 권한 → `startKind` 순서로 엔진 전에 거른다.
- `port/out/ChessRules.kt` + `adapter/out/chess/ChesslibAdapter.kt`
  - `materialDiff(fen, color)`: 기물 점수는 `MoveClassifier.pieceValue`를 쓴다
  - `hasMaximumCastlingRights(fen)`
  - `nonMatingMoves(fen)`: UCI 소문자
- `port/out/ChessEngine.kt` + `adapter/out/engine/StockfishEngineAdapter.kt`·`UciStockfishProcess.kt`: `evaluateAmong(fen, depth, moves)` → `go depth N searchmoves …`. 빈 목록은 `require`로 막는다(빈 목록이면 모든 수를 탐색해 뜻이 바뀐다).
- 문서: 패키지 README 4곳(domain·application·port·adapter), `docs/architecture.md` 퍼즐 생성 흐름, `docs/guide.md` 「어떤 장면이 나오나요」
- 규칙 예시: `.claude/rules/kotlin.md`·`docs/code-structure-rules.md`가 없어진 `PuzzleRules.MAX_PLAYER_MOVES`와 `MIN_UNIQUE_GAP = MoveClassifier.ONLY_MIN_WIN_GAP`을 예로 들고 있어 실제 코드로 바꿨다.

## 테스트

### 재현 테스트 (`GeneratePuzzlesServiceTest`) — 수정 전 실패 확인

| 테스트 | 수정 전 |
|---|---|
| 첫 수의 1·2순위 승률 차가 35%p를 넘지 않으면 퍼즐이 아니다 (vs trikss: Rxg5 +2.43 vs Qh2 0.00, 21%p) | `expected:<0> but was:<1>` |
| 메이트가 아닌 1수짜리 우세 퍼즐은 버린다 | `expected:<0> but was:<1>` |
| 유일수가 이어지면 내 수 3개를 넘어서도 이어간다 | `Missing elements from index 5` |
| 도중에 내 우세가 +2 아래로 떨어지면 퍼즐을 버린다 | `expected:<0> but was:<1>` |
| 1수 메이트라도 메이트가 아닌 최선수의 승률이 80%를 넘으면 유일수가 아니다 | `expected:<0> but was:<1>` |

### 더한 테스트
- `GeneratePuzzlesServiceTest`(31개)
  - 시작 조건: 승률 30%p, 기물 우위, +4 미만은 기물로 뒤진 장면만(trikss −2.23 → +3.88, 기물 −3), 캐슬링 권한, 게임 반복 장면
  - 우세 퍼즐: 강제 수 잘라내기, 정답 수순 반복, 내 수로 메이트
  - 메이트 퍼즐: 메이트까지 이어가기, 1수 메이트 80% 경계, 1수 메이트 여럿(`evaluateAmong`), 모든 수가 메이트, 도중에 유일하지 않음, 엔진이 메이트를 못 찾음
  - 기존 1수 퍼즐 전제 테스트는 내 수 2개 수순(`twoMoveLine`)으로 바꿨다
- `PuzzleRulesTest`(36개): 경계값을 넣었다. +2·+4, 승률 30%p·35%p·80%, 14·15·16수 메이트, 흑 관점, 반복 장면(캐슬링 권한 변화 포함)
- `ChesslibAdapterTest`(+8개)
  - `materialDiff`: trikss FEN에서 백 −3
  - `hasMaximumCastlingRights`: 킹이 갔다 돌아온 장면이면 false
  - `nonMatingMoves`: 백랭크 메이트 제외, 승격 수는 소문자
- `RealEngineAnalysisTest`(+1개, `RUN_ENGINE_TEST`): 실제 Stockfish에서 `searchmoves`로 Ra8#를 빼면 메이트가 아닌 수가 최선이 된다

## 검증
- 타깃 테스트 11개 클래스 179개 통과(`RUN_ENGINE_TEST=1`)
  - `PuzzleRulesTest`, `PuzzleTest`, `GeneratePuzzlesServiceTest`, `PuzzleGenerationWorkerTest`, `RunGameAnalysisServiceTest`, `CreateGameFromPgnServiceTest`, `ChesslibAdapterTest`, `ChesslibPuzzleThemeTaggerTest`, `RealEngineAnalysisTest`, `UciParserTest`, `UciParserMultiPvTest`
- 기존 퍼즐 다시 만들기(사용자와 정함)
  1. `puzzles`·`puzzle_attempts`·`puzzle_generations`를 `pg_dump --data-only`로 백업했다(세션 scratchpad).
  2. `puzzle_generations`를 비우고, 새 코드로 :8082 서버를 띄워 시작 백필로 분석된 16판을 다시 만들었다. 이미 떠 있던 :8081 서버는 그대로 뒀다.
  3. `GET /api/puzzles/random`·`/api/puzzles/themes` 응답을 확인했다.
- 결과: 퍼즐 5개 ⇒ **1개**. 남은 1개는 같은 자리라 ID와 풀이 기록이 그대로다. 빠진 4개의 풀이 기록 4건은 함께 지워졌다.

| 퍼즐 | 옛 정답 | 새 규칙에서 |
|---|---|---|
| gegsusgdhvhfgdudg #83 | Bg7+ Ke6 Bxb2 | **남음**(스큐어) |
| vs trikss #60 | Rxg5 Qf6 Bxe4 | 첫 수 승률 차 21%p ≤ 35%p |
| vs Lwk_Bry #20 | Bxg5(퀸 잡기) | 첫 수는 유일수(66.6%p)지만 다음 내 차례가 +3.21 vs +3.00 → 1수짜리라 버림 |
| vs Thomaster_1408 #12 | Bxf5 | 첫 수 35.6%p 유일수, 다음 내 차례 +4.66 vs +4.58 → 1수짜리라 버림 |
| gegsusgdhvhfgdudg #75 | Rb5 Kc6 Rxb7 | 상대 실수 직후 내가 이미 기물 +1 → 후보 제외 |

## 후속
- **1수 퍼즐**: 빠진 4개 중 2개가 "다음 내 차례가 유일하지 않은 1수 퍼즐"이다(지켜지지 않은 기물을 잡는 수). 리체스처럼 버리기로 사용자와 정했다(2026-12-12). 어차피 전체 게임으로 통계를 잡을 예정이라 지금 퍼즐 수가 적은 것은 괜찮다는 판단이다.
- **상대 핀 판정**(`ChesslibPuzzleThemeTagger.relativePin`): "나중에 핀된 칸을 잡음" 조건이 잡는 순간 핀이 살아 있는지 보지 않는다. 별도 수정으로 남긴다.
- **용어집 예시**: `docs/patch-notes/GLOSSARY.md` 4번 표 예시 문장 "최대 3번 연속 유일수를 맞춰야 해요"가 이제 동작과 다르다. 용어집은 사용자가 고치는 파일이라 그대로 뒀다.
- 작업 중 떠 있던 :8081 서버는 옛 코드였다. 사용자가 다시 띄웠다(2026-12-12).
