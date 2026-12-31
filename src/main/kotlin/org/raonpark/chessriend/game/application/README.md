# game.application

## 역할

`port/in`의 UseCase 인터페이스를 구현하는 **애플리케이션 서비스** 계층. 도메인 로직을 조립하고 `port/out`을 통해 외부와 통신한다. 전부 `@Service` + **생성자 주입**(포트 인터페이스에만 의존).

## 주요 구성요소

| 파일 | 구현 UseCase | 핵심 동작 |
| --- | --- | --- |
| `ImportGameService.kt` | `ImportGameUseCase` | 락·쿨다운 확인 → 가져올 게임 고르기(최신 N판 / 기간) → 오프닝 판정·저장 |
| `CreateGameFromPgnService.kt` | `CreateGameFromPgnUseCase` | PGN 파싱 → 시간·오프닝 판정 → 게임 생성·저장 (복수/`SetUp` 거절) |
| `GetGameService.kt` | `GetGameUseCase` | 게임 조회·검색·삭제·마지막 장면 재생·오프닝 집계·주석/메모 수정 |
| `RunGameAnalysisService.kt` | `RunGameAnalysisUseCase` | **분석 오케스트레이션**(아래) |
| `GetGameAnalysisService.kt` | `GetGameAnalysisUseCase` | 분석 단건 조회(strict/nullable) 및 목록 요약 일괄 조회 |
| `FolderService.kt` | `ManageFolderUseCase` | 폴더 CRUD와 게임 넣기/빼기 (중복 409, 없음 404) |
| `AnalysisLimiter.kt` | — (`@Component`) | 방문자·IP별 동시 분석 수 한도(`chess.analysis.limit`) |
| `AnalysisActivity.kt` | — (`@Component`) | 진행 중인 게임 분석 수. 전술 퍼즐 생성이 엔진 자리를 양보하는 기준 |
| `GeneratePuzzlesService.kt` | `GeneratePuzzlesUseCase` | **전술 퍼즐 생성**(아래) |
| `GenerateMistakePuzzlesService.kt` | `GenerateMistakePuzzlesUseCase` | **내 실수 퍼즐 생성**(아래) |
| `PuzzleGenerationWorker.kt` | `SchedulePuzzleGenerationUseCase` | 종류마다 따로인 크기 제한 큐로 퍼즐 생성. 넘친 게임과 백필은 DB에서 묶음으로 보충 |
| `OpeningSummaryService.kt` | `GetOpeningSummaryUseCase` | 오프닝 머리판 집계(수순·전적·분석한 게임 평균 cp loss) |
| `OpeningClassifier.kt` | — (`@Component`) | 수순을 재생해 가장 깊은 오프닝 포지션 이름 판정(실패 시 기존 이름 유지) |
| `OpeningReclassificationWorker.kt` | — (`@Component`) | 서버 시작 시 저장된 게임 오프닝을 일괄 재판정 |
| `GetPuzzleService.kt` | `GetPuzzleUseCase` | 직전 퍼즐 제외 무작위 출제와 테마별·내 실수 분류별·단계별 전체/안 푼 수 조회 |
| `RecordPuzzleAttemptService.kt` | `RecordPuzzleAttemptUseCase` | 퍼즐 존재 확인 후 방문자별 첫 풀이 결과만 기록 |

## 주요 흐름 — `RunGameAnalysisService`

`flow { }` 빌더로 진행률을 스트리밍한다.

1. **시작 절차**(게임마다 한 번에 하나씩): 진행 중인 분석에 합류 → 저장된 분석이면 바로 `Completed` → 게임 조회(404) → `AnalysisLimiter.acquire`(429) → 시작.
2. `ChessRules.reconstructFens`로 SAN을 FEN 배열로 재구성.
3. 각 포지션을 `ChessEngine.evaluate(fen, depth)`로 평가하며 `Progress` emit.
4. `ChessRules.analyzeMove` + `GameAnalyzer`/`MoveClassifier`로 수별 분류.
5. `GameAnalysisRepository.save` → 퍼즐 생성 예약 → 동시 자리 반납 → `Completed` emit.
6. 긴 루프에서 `ensureActive()`로 취소 신호를 확인한다.
7. **Single-flight 합치기**: 같은 `gameId` 동시 분석 요청은 스트림을 공유하고, 마지막 구독자가 이탈할 때만 엔진 작업을 취소한다.

한도는 엔진을 새로 돌릴 때만 센다(합류·저장된 분석은 제외). 동시에 진행하는 수만 막고, 분석할 수 있는 게임 수는 제한하지 않는다.

## 주요 흐름 — `GeneratePuzzlesService` (전술 퍼즐)

분석 저장 직후 `SchedulePuzzleGenerationUseCase.schedule` → 워커가 백그라운드에서 실행한다(분석 응답은 기다리지 않음).

1. 소유자 색(`ownerColor`)이 없으면 생성 완료 표시만 하고 0개 처리.
2. 상대의 `mistake`/`blunder` 중 반복 장면·캐슬링 권한 불일치 장면 제외.
3. `PuzzleRules.startKind`로 메이트/우세 퍼즐 후보를 가른다.
4. 엔진(MultiPV 2)으로 정답 수순을 만들고 1수 메이트는 비메이트 최선수를 따로 검증한다.
5. `PuzzleThemeTagger`와 추크츠방 엔진 비교로 테마를 붙이고 `replaceForGame`으로 교체한다.

## 주요 흐름 — `GenerateMistakePuzzlesService` (내 실수 퍼즐)

전술 퍼즐과 같은 예약으로 시작하지만 워커의 다른 큐에서 돈다(장면마다 몇 분 걸리는 깊은 평가가 전술 퍼즐을 막지 않게).

1. 소유자 색이 없으면 생성 완료 표시만 하고 0개 처리.
2. 내 수 중 `mistake`/`blunder`를 고르고, 그 수 직전 장면을 시작 장면으로 둔다.
3. `CandidateEngine`(깊이 30, 후보 5개)으로 평가하고 `MistakePuzzleRules.grade`로 정답·괜찮은 수·실패를 굳힌다.
4. `GamePhaseDivider`로 장면 단계를 매기고 `replaceForGame(MISTAKE)`로 교체한다(전술 퍼즐은 그대로).

## 데이터 접근

- 직접 SQL/jOOQ 없음 — 전부 `port/out` 경유.
- **트랜잭션**: 여러 쿼리를 묶는 `FolderService`의 생성·이름 변경·삭제만 `@Transactional`.
- **비동기**: 순차 작업은 `suspend fun`, 스트리밍은 `Flow`.

## 예외 처리

- 서비스는 `shared/exception`의 커스텀 예외를 throw한다(`ResponseEntity` 반환 금지, HTTP 매핑은 `GlobalExceptionHandler`).

## 변경 시 주의사항

- **포트에만 의존**: 구현 어댑터를 직접 주입하지 않는다.
- **취소 전파**: `CancellationException`을 삼키지 말고 rethrow, 장기 루프엔 `ensureActive()`.
- **import `max` 시맨틱**: 기간이 없으면 **중복 제거 전에** 잘라 최신 N판만 확인하고, 기간이 있으면 **중복 제거 후에** 잘라 다시 가져올 때 이어서 채운다. 성공 후에만 쿨다운이 시작된다.
- **분석 자리 반납**: `RunGameAnalysisService`는 끝(완료·실패)을 알리기 **전에** `Permit.releaseSlot()`을 부른다. 순서가 바뀌면 알림을 받고 바로 누른 다음 게임이 `CONCURRENT_LIMIT`으로 막힌다.
- **퍼즐 생성의 엔진 호출**: `GeneratePuzzlesService`에서 분석 풀을 쓸 때는 `chessEngine`을 직접 부르지 않고 `awaitSpareEngine()`을 거치는 같은 클래스의 `evaluate`·`evaluateAmong`을 쓴다.
- **시작 워커**: `PuzzleGenerationWorker`(`chess.puzzle.backfill-on-startup`)와 `OpeningReclassificationWorker`(`chess.opening.reclassify-on-startup`)는 테스트 프로필에서 꺼 둔다.
- 새 UseCase 추가 시 작업내역에 What/Why를 기록한다(`.claude/rules/docs.md`).
