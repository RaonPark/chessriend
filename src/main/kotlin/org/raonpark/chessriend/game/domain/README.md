# game.domain

## 역할

헥사고날 아키텍처의 **가장 안쪽 계층**. 체스 게임의 엔티티·값객체와 순수 분석 로직만 담는다.
**외부 의존성 zero** — Spring·jOOQ·R2DBC·chesslib 등을 절대 import하지 않는다(`domain-deps-check.sh` 훅이 강제). 상태 변경은 `data class` + `copy()`(불변).

## 주요 구성요소

| 파일 | 역할 |
| --- | --- |
| `Game.kt` | 핵심 애그리게이트(엔티티). `id`, 소스, 플레이어, `moves`, 결과, 시간통제, 오프닝, PGN, `annotations`, `note`(애칭·메모). `totalMoves`/`lastPosition` 계산 프로퍼티, `movesBy/moveAt` 헬퍼, `ownerColor()`(소유자 이름으로 내 색, 모르면 null — 퍼즐 생성용) |
| `Move.kt` | 단일 수: `number`, `color`, `san`, `fen`, `timeSpent?`, `comment?` |
| `MoveClock.kt` | `MoveClock(remaining, spent?)` + `PgnClocks.parseMainline(pgn)`: 원본 PGN의 본선 `[%clk h:mm:ss(.f)]`를 수 순서대로 읽음(변형선·NAG·결과 토큰 무시). `Game.moveClocks()`가 쓴 시간 = 직전 내 시계(첫 수는 초기 시간) − 남은 시계 + 증가 시간으로 계산, 시계 개수 ≠ 수 개수면 모두 null |
| `Player.kt` | `Player`(이름·레이팅) + `Players`(백/흑 쌍, `byColor()`) |
| `Color.kt` | enum `WHITE`/`BLACK` + `opposite()` |
| `ImportStatus.kt` | 한 (플랫폼, 닉네임)의 가져오기 상태: `latestGameAt?`(기간 없이 가져올 때의 시작 시각), `cooldownRemaining`. `cooldownRemainingSeconds`는 초로 **올려** 센다(0.2초 남아도 1초) |
| `GameResult.kt` | enum `WHITE_WIN`/`BLACK_WIN`/`DRAW` + PGN 결과 문자열 변환 |
| `TimeControl.kt` | `TimeControl`(초기시간·증분·카테고리, `fromString()`, PGN 태그 해석 `fromPgnTag(raw, event)`) + enum `TimeCategory`(ULTRABULLET…CORRESPONDENCE(일일 체스), OTHER(기타)) + `TimeCategory.infer`(기본+40×증분으로 분류) |
| `Opening.kt` | ECO 코드 + 이름(리체스 표 이름 "패밀리: 변화, 하위 변화"). `family`(`:` 앞), `variation`(`:` 뒤 첫 `,`까지, 없으면 null = 기본형) |
| `OpeningGroup.kt` | 오프닝 묶기: `OpeningCount`(이름별 수) → `OpeningFamilyCount.groupOf`(패밀리 → 변화 2단계. 패밀리·변화 모두 게임 많은 순·이름 순, 기본형은 변화 목록 맨 끝) + 목록 필터 `OpeningFilter`(`Family`/`Variation`/`Base`, `of()`가 패밀리 없는 변화·기본형과 둘 동시 지정을 `IllegalArgumentException`으로 거절) |
| `GameSource.kt` | enum `LICHESS`/`CHESS_COM`/`PGN` |
| `Annotation.kt` | `GameAnnotation`(수 코멘트 맵 + 변형선 + 포지션별 화살표 `moveArrows` + 사용자 `!?` 표시 `interestingMoves`), `Variation`(변형선별 `interestingMoves`, 수 범위 검증), `BoardArrow`(칸·hex 색 검증), 분석 값객체(`GameAnalysisData`, `MoveEvaluationData`, `EvalScore`) |
| `GameNote.kt` | 게임 애칭(≤50자)·메모(≤2000자). `of()`로 trim·빈 값 → null |
| `Folder.kt` | 사용자 폴더(이름 trim, 1~30자, `named()`) + `FolderSummary`(폴더 + 게임 수) |
| `GameSearchCriteria.kt` | 게임 목록 검색 조건(플랫폼·시간 분류 여러 개 `timeCategories`·결과 `OwnerOutcome`·상대 레이팅 `RatingBand`·오프닝 `OpeningFilter`·폴더·분석한 게임만 `analyzedOnly`) |
| `OpeningSummary.kt` | 오프닝 머리판: `OpeningLine`(수순 SAN + 끝 장면 FEN), `OutcomeCounts`(소유자 관점 승·무·패), 분석한 게임 수, 내 쪽 cp loss 평균(`of()`가 평균을 낸다, 없으면 null) |
| `ParsedPgn.kt` | PGN 파싱 중간 결과(태그·Event·수·코멘트·변형선·SetUp 여부). `ChessRules.parsePgn`의 반환 타입 |
| `analysis/GameAnalyzer.kt` | **object(순수 함수)**. 포지션 평가 배열 + 수 목록 → 수별 분류 계산. 프론트 `computeClassifications`와 1:1 |
| `analysis/MoveClassifier.kt` | **object(순수 함수)**. 기대 승률(Win%) 손실 기반 Blunder/Mistake/Inaccuracy 분류 + Brilliant(희생) 판정. lichess 승률 계수·Brilliant 임계값(승률 손실 < 2.0%p, 수 직후 둔 쪽 승률 ≥ 25%, 희생 = 순손실 ≥ 2, 또는 더 싼 기물에게 잡히며 순손실 ≥ 1 — `isSacrifice`). `evalAfterMoveToCp`: 수 직후 `mate 0`(부호 없음)은 방금 둔 쪽이 메이트시킨 것으로 해석 |
| `analysis/GameAnalysisSummary.kt` | 분석 → 백·흑별 분류 개수 + 평균 cp loss(±1000cp 제한). 게임 목록의 "분석됨" 요약 |
| `analysis/AnalysisProgress.kt` | `sealed interface`: `Progress(current, total)` / `Completed(analysis)`. SSE 스트림 이벤트 |
| `analysis/PositionEvalKey.kt` | 포지션 평가 캐시 키 — FEN 앞 4필드(기물배치·차례·캐슬링·앙파상) 정규화 + `depth` + `multiPv` |
| `puzzle/Puzzle.kt` | 전술 퍼즐 — 상대 실수(mistake/blunder) 직후 내 차례 포지션 + 정답 UCI 라인(항상 내 수로 끝, 홀수 길이) + 실전 수·찾음 여부 + `themes`. 게임에 종속(DB CASCADE) |
| `puzzle/PuzzleRules.kt` | **object(순수 함수)**. 리체스 퍼즐 생성기(lichess-puzzler `generator.py`)를 옮긴 퍼즐 생성 규칙. 후보 = 상대 mistake/blunder 직후. `startKind`: 이미 기물로 앞서 있거나 이미 +3 넘게 이기던 장면 제외, 15수 안 메이트면 메이트 퍼즐, 상대 수로 승률 +30%p 초과·+2 이상이면 우세 퍼즐(+4 미만은 기물로 뒤진 장면만). `isValidAttack`: 1·2순위 Win% 차 > 35%p, 1수 메이트는 메이트 아닌 최선수 ≤ 80%. `keepsAdvantage`(+2)·`keepsMate`(15수)·`finishAdvantageLine`(상대 수·강제 수로 끝나면 잘라내고 1수짜리 버림)·`repeatedPositions`/`isRepetition`(반복 장면 제외). 추크츠방 판정(널 무브 시 상대 승률 +15%p, 상대 합법 수 ≤ 15일 때만 확인) |
| `puzzle/PuzzleKind.kt` | 퍼즐 찾는 방식 enum: `MATE`(메이트까지, 내 차례마다 유일수) / `ADVANTAGE`(유일수인 동안 이어 감) |
| `puzzle/SolutionStep.kt` | 우세 퍼즐 수순의 한 수 + 강제 수(합법 수 하나) 여부 — 마지막 내 수가 강제 수면 잘라낸다 |
| `puzzle/PuzzleTheme.kt` | 전술 테마 enum 18개(체크메이트·더블/디스커버드 체크·디스커버드 어택·포크·지켜지지 않은 기물·절대/상대 핀·스큐어·X-ray·트래핑·유인(디코이 통합)·디플렉션·정리 희생·간섭·사잇수·조용한 수·추크츠방). 선언 순서 = 화면 표시 순서 |
| `puzzle/PuzzleWithGame.kt` | 퍼즐 + 출처 게임 (출제 화면용) |
| `puzzle/PuzzleAttempt.kt` | 풀이 기록 `PuzzleAttempt(visitorId, puzzleId, outcome, hintUsed, attemptedAt)` + `PuzzleOutcome`(SOLVED: 한 번도 안 틀림, 힌트 허용 / FAILED: 한 번이라도 틀림 / REVEALED: 안 틀리고 정답 보기) + `PuzzleCount(total, remaining)` + 출제 조건 `PuzzleFilter(theme, excludeId, unsolvedBy)` |
| `VisitorId.kt` | 브라우저 익명 방문자 ID(UUID). 로그인 전이라 풀이 기록 주인을 구분하는 용도일 뿐 인증이 아니다. `parse`는 표준 8-4-4-4-12 형식만 허용(그 외 400) |
| `analysis/PieceKind.kt` | enum(PAWN…KING). 분석 로직과 chesslib 결합도 분리용 |

## 주요 흐름

1. 어댑터/애플리케이션이 외부 데이터를 `Game`·`Move` 등 도메인 객체로 변환해 들고 들어온다.
2. 분석 시 `GameAnalyzer`/`MoveClassifier`가 (평가 배열, 수, 희생 컨텍스트)를 받아 순수 계산으로 분류를 산출한다.
3. 도메인은 I/O를 모른다 — 저장·조회·엔진 호출은 전부 포트 너머의 책임.

## 데이터 접근

- 없음. 영속성/직렬화는 어댑터 계층(`adapter/out/persistence`)이 담당한다.

## 예외 처리

- 입력 불변식 위반은 `IllegalArgumentException`(또는 `shared/exception`의 커스텀 예외)으로 표현. 도메인 안에서 HTTP·프레임워크 타입을 다루지 않는다.

## 변경 시 주의사항

- **순수성 유지**: 외부 라이브러리 import 금지. 체스 규칙이 필요하면 도메인이 아니라 `port/out/ChessRules`를 통해 어댑터에 위임.
- **분석 로직 동기화**: 수 분류는 백엔드(`GameAnalyzer`/`MoveClassifier`)에서만 계산한다(프론트 `utils/classification.ts`의 `computeClassifications`는 현재 미사용). 평균 cp loss는 백엔드 `GameAnalysisSummary`와 프론트 `utils/cpLoss.ts`·`analysisStats.ts`가 같은 규칙(±1000 제한, 수 직후 `mate 0` 처리)이어야 목록과 상세 화면 값이 일치한다.
- **불변 유지**: 새 필드는 `val` + `copy()`. 가변 컬렉션 노출 금지.
