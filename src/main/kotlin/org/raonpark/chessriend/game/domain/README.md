# game.domain

## 역할

헥사고날 아키텍처의 **가장 안쪽 계층**. 체스 게임의 엔티티·값객체와 순수 분석·퍼즐 규칙만 담는다.
**외부 의존성 zero** — Spring·jOOQ·R2DBC·chesslib 등을 절대 import하지 않는다(`domain-deps-check.sh` 훅이 강제). 상태 변경은 `data class` + `copy()`(불변).

## 주요 구성요소

| 파일 | 역할 |
| --- | --- |
| `Game.kt` | 핵심 애그리게이트(엔티티). 수순·결과·오프닝·주석·애칭/메모와 `ownerColor()` 등 헬퍼 |
| `Move.kt` | 단일 수 값객체(`number`, `color`, `san`, `fen`, `timeSpent?`, `comment?`) |
| `MoveClock.kt` | PGN `[%clk]` 본선 파싱(`PgnClocks`)과 수별 남은·사용 시간 계산 |
| `Player.kt` | `Player`(이름·레이팅)와 백/흑 쌍 `Players` |
| `Color.kt` | enum `WHITE`/`BLACK` + `opposite()` |
| `ImportStatus.kt` | 플랫폼·닉네임별 마지막 게임 시각과 남은 쿨다운(초 단위 올림) |
| `GameResult.kt` | enum `WHITE_WIN`/`BLACK_WIN`/`DRAW` + PGN 결과 변환 |
| `TimeControl.kt` | 초기 시간·증분·PGN 태그 해석 및 `TimeCategory` 분류 규칙 |
| `Opening.kt` | ECO 코드와 리체스 오프닝 이름 파싱(`family`, `variation`) |
| `OpeningGroup.kt` | 오프닝 패밀리 → 바리에이션 2단계 집계(`OpeningFamilyCount`)와 필터 검증(`OpeningFilter`) |
| `GameSource.kt` | enum `LICHESS`/`CHESS_COM`/`PGN` |
| `Annotation.kt` | 수 코멘트·변형선·화살표·`!?` 표시와 분석 결과 값객체 |
| `GameNote.kt` | 게임 애칭(≤50자)·메모(≤2000자) 값객체 |
| `Folder.kt` | 사용자 폴더(1~30자)와 게임 수 포함 `FolderSummary` |
| `GameSearchCriteria.kt` | 목록 검색 조건(`RatingBand`, `OwnerOutcome`, 오프닝·시간·폴더·분석 필터) |
| `OpeningSummary.kt` | 오프닝 머리판 값객체(수순·전적·분석 수·평균 cp loss) |
| `ParsedPgn.kt` | `ChessRules.parsePgn`의 반환용 PGN 파싱 중간 결과 |
| `analysis/GameAnalyzer.kt` | 평가 배열과 수 목록으로 수별 분류 계산(순수 `object`) |
| `analysis/MoveClassifier.kt` | Win% 손실 기반 수 분류와 Brilliant(희생) 판정(순수 `object`) |
| `analysis/GameAnalysisSummary.kt` | 진영별 수 분류 개수와 평균 cp loss 집계 |
| `analysis/AnalysisProgress.kt` | SSE 분석 스트림 이벤트 `sealed interface`(`Progress` / `Completed`) |
| `analysis/AnalysisLimit.kt` | 분석 한도 값 — 막힌 이유 enum, 요청자(방문자·네트워크), 시작 가능 여부 |
| `analysis/PositionEvalKey.kt` | 포지션 평가 캐시 키(FEN 앞 4필드 + `depth` + `multiPv`) |
| `analysis/PieceKind.kt` | 기물 enum(`PAWN`…`KING`, chesslib 결합 분리용) |
| `analysis/GamePhase.kt` | 장면 단계 enum과 리체스 Divider 이식(`GamePhaseDivider`, MIT 고지 `NOTICE`) |
| `analysis/EngineLine.kt` | 엔진 후보 수 한 줄(수·평가·수순)과 깊은 평가 결과 `CandidateAnalysis` |
| `puzzle/Puzzle.kt` | 퍼즐 엔티티 — 전술·내 실수 공통(포지션·정답 UCI·실전 수·출처 게임 ID)과 종류별 불변식 |
| `puzzle/PuzzleMode.kt` | 퍼즐 종류 enum(`TACTIC` / `MISTAKE`) |
| `puzzle/MistakePuzzleRules.kt` | 내 실수 퍼즐 출제 규칙과 후보 판정(`CandidateGrade` 정답·괜찮은 수·실패) |
| `puzzle/PuzzleRules.kt` | 리체스 퍼즐 생성기 규칙 이식(출제 후보·유일수·반복 제외·추크츠방 판정) |
| `puzzle/PuzzleKind.kt` | 퍼즐 종류 enum(`MATE` / `ADVANTAGE`) |
| `puzzle/SolutionStep.kt` | 우세 퍼즐 수순의 한 수와 강제 수 여부 |
| `puzzle/PuzzleTheme.kt` | 전술 테마 enum 18개 (선언 순서 = 화면 표시 순서) |
| `puzzle/PuzzleWithGame.kt` | 출제 화면용 퍼즐 + 출처 게임 묶음 |
| `puzzle/PuzzleAttempt.kt` | 방문자별 풀이 기록, `PuzzleOutcome`, 개수·출제 범위(`PuzzleScope`)·필터 값객체 |
| `VisitorId.kt` | 익명 방문자 UUID 값객체(표준 형식 검증, 인증 아님) |

## 주요 흐름

1. 어댑터/애플리케이션이 외부 데이터를 `Game`·`Move` 등 도메인 객체로 변환해 들고 들어온다.
2. 분석 시 `GameAnalyzer`/`MoveClassifier`가 평가 배열과 수 맥락을 받아 순수 계산으로 분류를 산출한다.
3. 도메인은 I/O를 모른다 — 저장·조회·엔진 호출은 전부 포트 너머의 책임.

## 데이터 접근

- 없음. 영속성/직렬화는 어댑터 계층(`adapter/out/persistence`)이 담당한다.

## 예외 처리

- 입력 불변식 위반은 `IllegalArgumentException`(또는 `shared/exception` 커스텀 예외)으로 표현한다. 도메인 안에서 HTTP·프레임워크 타입을 다루지 않는다.

## 변경 시 주의사항

- **순수성 유지**: 외부 라이브러리 import 금지. 체스 규칙이 필요하면 `port/out/ChessRules`로 위임한다.
- **분석 로직 동기화**: 수 분류는 백엔드만 계산한다. 평균 cp loss 규칙(±1000 제한, 수 직후 부호 없는 `mate 0`을 방금 둔 쪽 승리로 해석)은 프론트 `utils/cpLoss.ts`·`analysisStats.ts`와 맞춘다.
- **불변 유지**: 새 필드는 `val` + `copy()`. 가변 컬렉션 노출 금지.
