# game.application

## 역할

`port/in`의 UseCase 인터페이스를 구현하는 **애플리케이션 서비스** 계층. 도메인 로직을 조립(orchestrate)하고 `port/out`(Repository·Client·Engine·Rules)을 통해 외부와 통신한다. 전부 `@Service` + **생성자 주입**(포트 인터페이스에만 의존, 구현체 직접 주입 금지).

## 주요 구성요소

| 파일 | 구현 UseCase | 핵심 동작 |
| --- | --- | --- |
| `ImportGameService.kt` | `ImportGameUseCase` | 소스에 맞는 `ChessGameClient` 선택 → `Flow<Game>` 중복 제거(`existsBySourceGameId`) + `max` 제한 → 오프닝 판정(`OpeningClassifier`) → 저장. Flow 취소가 상류 WebClient까지 전파 |
| `CreateGameFromPgnService.kt` | `CreateGameFromPgnUseCase` | PGN 문자열 → `ChessRules.parsePgn` → `TimeControl.fromPgnTag`(TimeControl·Event 태그) → 오프닝 판정(`OpeningClassifier`, 표에 없으면 PGN 태그) → `Game` 생성·저장. 복수 게임/`SetUp`·FEN 태그는 거절 |
| `GetGameService.kt` | `GetGameUseCase` | 조회(없으면 `GameNotFoundException`)·삭제·일괄/전체 삭제·검색 조건 페이지 조회(`GameSearchCriteria`, `PagedResult`)·오프닝 패밀리 → 변화 게임 수(`OpeningFamilyCount.groupOf`)·주석/애칭·메모 업데이트 |
| `RunGameAnalysisService.kt` | `RunGameAnalysisUseCase` | **분석 오케스트레이션**(아래) |
| `GetGameAnalysisService.kt` | `GetGameAnalysisUseCase` | `getAnalysis`(없으면 예외) / `findAnalysis`(없으면 null) 두 계약 + `findSummaries`(목록용 `GameAnalysisSummary` 일괄) |
| `FolderService.kt` | `ManageFolderUseCase` | 폴더 생성(+게임 넣기)·이름 변경·삭제(이름 중복 → `DuplicateFolderNameException` 409, 없음 → `FolderNotFoundException` 404), 게임 넣기/빼기, 게임별 폴더 조회 |
| `SaveGameAnalysisService.kt` | `SaveGameAnalysisUseCase` | 게임 존재 확인 후 `GameAnalysisRepository`에 위임 저장 → 퍼즐 생성 예약 |
| `GeneratePuzzlesService.kt` | `GeneratePuzzlesUseCase` | **전술 퍼즐 생성**(아래) |
| `PuzzleGenerationWorker.kt` | `SchedulePuzzleGenerationUseCase` | `Channel` 큐 + 단일 코루틴이 게임을 하나씩 생성(대기 중 중복 예약 무시, 한 게임 실패해도 계속). 서버 시작 시(`ApplicationReadyEvent`) 생성 표시 없는 분석 게임을 백필(`chess.puzzle.backfill-on-startup`, 테스트 프로필은 false) |
| `OpeningClassifier.kt` | — (`@Component`) | 수순 SAN을 `ChessRules.reconstructFens`로 재생 → 뒤에서부터 `OpeningBook.lookup`, 처음 걸린(가장 깊은) 이름. 순서가 바뀌어 같은 포지션이 된 게임(트랜스포지션)도 같은 이름. 표에 없거나 수가 없으면 플랫폼·PGN이 준 이름(fallback) |
| `OpeningReclassificationWorker.kt` | — (`@Component`) | 서버 시작 시(`ApplicationReadyEvent`, `chess.opening.reclassify-on-startup` 기본 true, 테스트 프로필 false) 모든 게임을 200개씩 다시 판정해 이름이 바뀐 게임만 `updateOpening`. 판정 규칙·표를 바꾼 뒤 저장된 이름을 맞추는 용도 |
| `GetPuzzleService.kt` | `GetPuzzleUseCase` | 직전 퍼즐 제외 무작위(그것뿐이면 직전 퍼즐 제외만 풀고 테마·안 푼 조건은 유지) + 출처 게임 묶기, 테마별 전체/안 푼 수(없는 테마 0) |
| `RecordPuzzleAttemptService.kt` | `RecordPuzzleAttemptUseCase` | 퍼즐 존재 확인(없으면 `PuzzleNotFoundException` 404) 후 첫 결과만 기록 |

## 주요 흐름 — `RunGameAnalysisService`

`flow { }` 빌더로 진행률을 스트리밍한다.

1. 게임 조회 → `ChessRules.reconstructFens`로 SAN을 FEN 배열로 재구성(부분 재생 시 warn 로그)
2. 각 포지션을 `ChessEngine.evaluate(fen, depth)`로 평가하며 `AnalysisProgress.Progress(current, total)` emit
3. `ChessRules.analyzeMove`로 희생 컨텍스트 계산 → `GameAnalyzer`/`MoveClassifier`로 수별 분류
4. `GameAnalysisRepository.save` 후 `AnalysisProgress.Completed(analysis)` emit
5. 긴 루프에서 `ensureActive()`로 취소 신호를 확인(취소 시 즉시 중단)

## 주요 흐름 — `GeneratePuzzlesService` (전술 퍼즐)

분석 저장(`RunGameAnalysisService`/`SaveGameAnalysisService`) 직후 `SchedulePuzzleGenerationUseCase.schedule` → 워커가 백그라운드에서 호출. 분석 응답은 퍼즐 생성을 기다리지 않는다.

1. 소유자 색(`Game.ownerColor`)이 없으면 퍼즐 0개(생성 완료 표시만)
2. 저장된 분석에서 **상대의 mistake/blunder** 를 찾고, 그 직후 내 차례 포지션을 엔진으로 재평가(MultiPV 2)
3. `PuzzleRules.canStart`(내 승률 ≥ 70% + 유일수/1수 메이트) 통과 시 최선수 → 상대 최선 응수 → 내 차례가 또 유일수면 이어간다(내 수 최대 3개, 게임 끝나면 종료). 탈락 사유는 DEBUG 로그(`puzzle candidate rejected`)
4. 테마: `PuzzleThemeTagger.tag`(보드 기하) + 추크츠방(`zugzwangProbes` 후보마다 실제 차례 vs 널 무브를 엔진으로 비교)
5. 실전 수 분류가 실수 계열이 아니면 `foundInGame` → `PuzzleRepository.replaceForGame`

## 데이터 접근

- 직접 SQL/jOOQ 없음 — 전부 `port/out` 인터페이스 경유(`GameRepository`, `GameAnalysisRepository`, `ChessGameClient`, `ChessEngine`, `ChessRules`).
- **트랜잭션**: 대부분 UseCase는 단일 저장 또는 원자적 UPSERT라 명시적 경계가 없다. 여러 쿼리를 묶어야 하는 `FolderService`의 생성(폴더 + 게임 넣기)·이름 변경·삭제는 `@Transactional`(R2DBC 트랜잭션 매니저, `suspend` 함수 지원).
- **비동기**: 순차 작업은 평범한 `suspend fun`, 스트리밍은 `Flow`. 병렬이 필요하면 `coroutineScope { async {} }`(현재는 미사용).

## 예외 처리

- 서비스는 `shared/exception`의 커스텀 예외를 **throw**한다(`GameNotFoundException`, `GameAnalysisNotFoundException`, `FolderNotFoundException`, `DuplicateFolderNameException` 등). `ResponseEntity` 반환 금지 — HTTP 매핑은 `GlobalExceptionHandler`가 담당.

## 변경 시 주의사항

- **포트에만 의존**: 구현 어댑터를 직접 주입하지 말 것.
- **취소 전파**: `CancellationException`을 삼키지 말고 rethrow, 장기 루프엔 `ensureActive()`.
- **import `max` 시맨틱**: 제한은 **중복 제거 후** 적용된다(가져온 게임 수가 아니라 신규 저장 기준). 변경 시 의도 확인.
- 새 UseCase 추가 시 `docs/work-logs/{영역}/{브랜치}_작업내역.md`에 What/Why 기록(`.claude/rules/docs.md`).
