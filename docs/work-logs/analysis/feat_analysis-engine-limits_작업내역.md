# 게임 분석의 서버 Stockfish 사용 상한

> 계약 확정: 2026-12-25
> **이후 변경 (2026-12-25)**: 하루 횟수 제한(방문자 20회·IP 100회)을 뺐다. 가져온 게임을 모두 분석하려고 만든 앱이라, 분석할 수 있는 게임 수를 막으면 안 된다는 사용자 결정이다. 동시 분석 제한만 남긴다. 아래 「계약」 절은 처음 정한 내용이고, 하루 횟수·`DAILY_LIMIT`·`dailyLimit`·`remainingToday`·`zone`·일일 카운터는 코드에 없다. 「What」부터는 바뀐 뒤 기준이다.

## 요청

- 공개 배포 전에 서버 CPU 상한을 만든다. 서버 Stockfish는 「게임 분석」을 누를 때만 쓴다(확정 정책).
- 방문자당 동시 분석·일일 횟수 제한, 같은 게임 합류, 분석 저장 API 제거, 퍼즐 생성 큐 상한, 엔진 풀 크기 기준 문서.
- 범위 아님: 게임 공용화, 방문자별 보관함, 로그인, 실시간 평가.

## 조사

| 항목 | 결과 |
|---|---|
| 같은 게임 합류(single-flight) | **이미 있다**(`RunGameAnalysisService`, PR #42). 동시 요청 → 엔진 1회 테스트도 있다. 한 명 이탈·마지막 이탈 테스트는 없다 |
| CPU를 쓰는 엔진 프로세스 | 분석 풀 `pool-size`개 + 내 실수 퍼즐 전용 1개. 모두 `Threads=1`이라 엔진 CPU는 이미 `pool-size + 1`코어를 넘지 않는다 |
| 분석하기와 자리를 다투는 쪽 | 전술 퍼즐뿐이다. 분석 풀을 함께 쓴다. 내 실수 퍼즐은 전용 프로세스라 풀 자리는 쓰지 않고 CPU만 쓴다 |
| 이미 분석한 게임에 `/run`을 다시 호출 | 처음부터 다시 돌고 저장한다. 화면에는 버튼이 없지만 API로는 된다 |
| 스트림 시작 전 거절 | 첫 이벤트 전에 던진 예외는 HTTP 429로 나간다(가져오기 쿨다운 테스트로 확인) |
| 메모 저장 요청의 `analysis` 필드 | 받아도 버린다. 분석 위조 통로가 아니다 |
| 로컬 DB (분석 25판) | 퍼즐 생성 대기: 전술 0판, 내 실수 23판 |

## 계약

### 둘 곳

`game/` 안. 한도 규칙은 `game/domain/analysis/`, 일일 카운터는 쿨다운과 같은 `shared/resilience/`(local·redis 두 구현).

### DB

새 테이블·컬럼 없음. 마이그레이션 없음.

### API

| 엔드포인트 | 요청 | 응답 (null 허용) | 에러 |
|---|---|---|---|
| `GET /api/games/{gameId}/analysis/run/status` (새) | 헤더 `X-Visitor-Id` 필수 | `blockedBy?`, `dailyLimit?`, `remainingToday?` (횟수 제한을 끄면 둘 다 null) | 400 방문자 ID 없음·형식 오류 / 404 `GameNotFound` |
| `GET /api/games/{gameId}/analysis/run` | 쿼리 `visitorId` 필수 (새) | SSE `progress`·`complete` 그대로 | 400 / 404 / 429 `AnalysisLimitExceeded` + `Retry-After` (새) / 503·504 그대로 |
| `POST /api/games/{gameId}/analysis` | — | **제거** | |

### BE↔FE 값

| 값 | 백엔드 | 프론트 | 화면 문구 |
|---|---|---|---|
| `DAILY_LIMIT` | `AnalysisBlockReason` enum | 같은 이름의 유니온 타입 | 오늘 분석 횟수를 모두 사용했습니다. |
| `CONCURRENT_LIMIT` | 〃 | 〃 | 다른 게임을 분석하고 있습니다. |

### 한도 (`chess.analysis.limit`, 0이면 끔)

| 설정 | 기본값 | 뜻 |
|---|---|---|
| `visitor-concurrent` | 1 | 방문자가 시작해 진행 중인 분석 수 |
| `visitor-daily` | 20 | 방문자가 하루에 시작할 수 있는 분석 수 |
| `ip-concurrent` | 2 | 같은 IP에서 시작해 진행 중인 분석 수 |
| `ip-daily` | 100 | 같은 IP에서 하루에 시작할 수 있는 분석 수. 학교·통신사처럼 IP를 나눠 쓰는 경우 때문에 넉넉히 둔다 |
| `zone` | `Asia/Seoul` | 자정에 횟수를 되돌리는 시간대 |

`/run` 요청 처리 순서:

| 순서 | 상황 | 처리 | 횟수 |
|---|---|---|---|
| 1 | 게임이 없음 | 404 | 안 셈 |
| 2 | 같은 게임이 분석 중 | 진행 중인 스트림에 합류. 한도를 다 썼어도 된다 | 안 셈 |
| 3 | 저장된 분석이 있음 | 엔진을 돌리지 않고 `complete`로 바로 돌려준다 | 안 셈 |
| 4 | 동시 한도 초과 | 429 `CONCURRENT_LIMIT` | 안 셈 |
| 5 | 일일 한도 초과 | 429 `DAILY_LIMIT` | 안 셈 |
| 6 | 시작 | 분석 1회 | 셈 |

- 시작한 뒤 서버 오류로 실패하면 횟수를 돌려준다. 사용자가 중단하면 돌려주지 않는다(중단을 되풀이해 한도를 피하는 것을 막는다).
- 시작한 사람이 나가도 합류한 구독자가 있으면 분석은 계속되고, 동시 자리는 분석이 끝날 때 반납한다. 마지막 구독자가 나가면 취소를 정하는 순간 반납한다.
- IPv6는 /64 앞부분으로 묶는다. 한 사용자가 주소를 거의 무한히 바꿀 수 있어서다.

### 퍼즐 생성 큐 (`chess.puzzle`)

| 설정 | 기본값 | 뜻 |
|---|---|---|
| `queue-capacity` | 100 | 종류(전술·내 실수)마다 메모리에서 기다리는 게임 수 |
| `refill-batch-size` | 20 | DB에서 한 번에 가져와 예약하는 게임 수. 시작 시 백필도 이 수만큼씩 |
| `backfill-on-startup` | `true` 그대로 | |

- **누락 방지**: 큐는 버퍼일 뿐이고 할 일의 기준은 DB다. 큐가 차서 못 넣은 게임은 생성 표시가 없으므로, 큐가 비면 워커가 다음 20판을 DB에서 다시 가져온다. 남은 게임이 없으면 조회를 멈춘다.
- 대기 조건: 생성 표시가 없음 → 생성 표시가 없거나 **분석보다 오래됨**.
- 생성에 실패한 게임은 지금처럼 다음 서버 시작 때 다시 시도한다. 같은 게임을 끝없이 되풀이하지 않게 그때까지 제외한다.
- **엔진 자리 양보**: 진행 중인 게임 분석 수가 `pool-size` 이상이면 전술 퍼즐은 다음 포지션을 평가하기 전에 기다린다. 이미 평가 중인 포지션 하나는 끝낸다.

### 엔진 풀 크기 기준 (`src/README.md`)

`CHESS_ENGINE_POOL_SIZE = vCPU − 2` (최소 1). 하나는 내 실수 퍼즐 전용 엔진, 하나는 JVM·DB 몫이다.

| vCPU | 풀 크기 | 엔진 해시 메모리 (풀 × 128MB + 256MB) |
|---|---|---|
| 2 | 1 | 384MB |
| 4 | 2 | 512MB |
| 8 | 6 | 1,024MB |

`CHESS_ENGINE_THREADS`는 1로 둔다. 올리면 프로세스마다 그만큼 코어를 더 쓴다.

### 화면

기존 「게임 분석」 줄만 바뀐다. 막혔을 때 버튼을 끄고, 옆의 안내 문장 자리에 위 문구를 보여 준다. 한도가 남아 있으면 지금과 같다(남은 횟수는 표시하지 않는다). `CONCURRENT_LIMIT`일 때만 5초마다 상태를 다시 받아 버튼을 되살린다.

### 의사결정

| 항목 | 제안 | 다른 방법과 이유 |
|---|---|---|
| 방문자 식별 | `/run`은 쿼리 파라미터, 상태 조회는 헤더 | 쿠키: 지금의 localStorage ID와 별개로 관리할 곳이 하나 는다. fetch 스트리밍: 헤더와 429를 직접 다룰 수 있지만 SSE 파싱을 새로 짜야 한다. ID는 인증 값이 아니라 주소에 남아도 권한이 새지 않는다 |
| 거절 알림 | 누르기 전에 상태로 막고, 그래도 429가 나면 상태를 다시 받아 문구를 보여 준다 | 가져오기 쿨다운과 같은 방식 |
| 일일 카운터 저장 | `chessriend.infra.store`(local·redis) | DB 테이블: 재시작해도 남지만 테이블과 정리 작업이 생긴다. local은 서버를 다시 시작하면 횟수가 0으로 돌아간다 |
| 동시 자리 저장 | 서버 메모리 | 합류와 엔진 풀도 서버별이라 범위가 같다 |
| 저장된 분석이 있을 때 | 그대로 돌려준다 | "분석은 게임당 1회"(`update_no_reanalysis`)와 같다 |

### 배포할 때 필요한 것

프록시(nginx·로드밸런서) 뒤에서는 모든 요청이 프록시 IP로 보여, 그대로 두면 방문자 전체가 `ip-daily`를 나눠 쓴다. `server.forward-headers-strategy`를 환경변수로 열어 두고(기본 `none`), 프록시가 클라이언트가 보낸 `X-Forwarded-For`를 **덮어쓰게** 해야 한다. 이어 붙이면 IP를 속일 수 있다.


## What

- **분석 한도**: 방문자(1건)와 IP(2건)마다 동시에 진행하는 분석 수를 센다. 넘으면 429 + `Retry-After`. 누르기 전에 확인하는 `GET …/analysis/run/status`를 더했다. 분석할 수 있는 게임 수는 제한하지 않는다.
- **같은 게임 합류**: 있던 single-flight 앞에 게임별 시작 절차를 두어, 동시에 누른 두 요청 중 한쪽이 거절되지 않게 했다. 이미 분석한 게임은 엔진을 돌리지 않고 저장된 결과를 준다.
- **분석 저장 API 제거**: `POST /api/games/{gameId}/analysis`와 `SaveGameAnalysisUseCase`·서비스·프론트의 `submitAnalysis`·`useSubmitAnalysis`를 지웠다.
- **퍼즐 생성 큐**: 무제한 큐를 100판 큐로 바꾸고, 넘친 게임과 시작 시 백필은 DB에서 20판씩 다시 가져온다. 전술 퍼즐은 게임 분석이 엔진 풀을 다 쓰는 동안 기다린다.
- **화면**: 한도에 걸리면 **게임 분석** 버튼을 끄고 옆에 문구를 보여 준다.
- **문서**: 엔진 풀 크기 기준과 프록시 설정을 `src/README.md`에 적었다.

## Why

로그인 없이 공개하면 누구나 서버 Stockfish를 돌릴 수 있다. 엔진 프로세스 수는 이미 정해져 있어 CPU가 무한히 늘지는 않지만, 한 사람이 자리를 다 차지하면 다른 사람은 분석을 못 한다. 방문자 ID는 새로 만들기 쉬워 IP 한도를 함께 둔다. 항목별 이유는 위 의사결정 표에 있다.

구현하면서 정한 것

| 항목 | 정한 것 | 이유 |
|---|---|---|
| 자리 반납 시점 | 완료·실패를 알리기 전, 중단은 취소를 정하는 순간 | 알림을 받자마자 다음 게임을 눌러도 막히지 않게 |
| 하루 횟수 제한 | 만들었다가 뺐다 | 모든 게임을 분석하는 것이 앱의 목적이다. 꺼 둔 채 남기지 않고 카운터(`UsageCounter`)까지 지웠다 |
| 상태 조회 실패 | 화면에서 막지 않는다 | 한도는 서버가 다시 확인한다 |

## 변경 파일

| 영역 | 파일 |
|---|---|
| 한도 | `domain/analysis/AnalysisLimit.kt`, `application/AnalysisLimiter.kt`, `application/AnalysisLimitProperties.kt`, `adapter/in/web/ClientNetworks.kt`, `shared/exception/Exceptions.kt` |
| 분석 실행 | `application/RunGameAnalysisService.kt`, `port/in/RunGameAnalysisUseCase.kt`, `adapter/in/web/GameAnalysisController.kt`, `adapter/in/web/GameResponse.kt` |
| 퍼즐 큐 | `application/PuzzleGenerationWorker.kt`, `application/PuzzleGenerationProperties.kt`, `application/AnalysisActivity.kt`, `application/GeneratePuzzlesService.kt`, `port/out/PuzzleRepository.kt`, `adapter/out/persistence/PuzzlePersistenceAdapter.kt` |
| 삭제 | `SaveGameAnalysisUseCase.kt`, `SaveGameAnalysisService.kt`, `SaveGameAnalysisServiceTest.kt` |
| 설정 | `application.yml` |
| 프론트 | `types/game.ts`, `api/gameApi.ts`, `api/queries.ts`, `api/mutations.ts`, `api/queryKeys.ts`, `components/GameViewer.tsx` |
| 문서 | `src/README.md`, 패키지 README 5개, `docs/architecture.md`, `docs/guide.md`, `frontend/README.md`, `.claude/rules/`(`spring`·`be-fe-sync`·`playwright`) |

## 검증 (2026-12-25)

| 확인 | 결과 |
|---|---|
| 백엔드 전체 테스트 | 711개, 실패 0, 건너뜀 4 |
| 프론트 전체 테스트·lint·`build` | 608개 통과, lint·build 성공 |

실서버(일회용 DB). 마지막 줄만 하루 횟수 제한을 뺀 뒤에 확인했고, 나머지는 빼기 전에 확인했다

| 검증 목표 | 결과 |
|---|---|
| 같은 게임 동시 요청 → 1회 실행 | 두 방문자가 함께 눌러 서버 로그의 분석 1회 |
| 한 명 이탈 → 나머지는 완료까지 | 시작한 쪽이 이벤트 7개를 받고 나간 뒤, 남은 쪽이 44개를 더 받아 `complete` |
| 동시 한도 초과 | 429 `CONCURRENT_LIMIT`. 다른 탭에서 버튼이 꺼지고 문구가 나오고, 앞 분석이 끝나자 다시 켜짐 |
| 중단 후 다른 게임 | 자리 반납까지 6ms |
| 백필 제한 | 묶음 크기 2로 3판 → 2판, 1판으로 나눠 가져오고 모두 생성 표시됨 |
| 게임 수 제한 없음 | 한 방문자가 25판을 연달아 분석해 25판 모두 완료, 거절 0 (깊이 6) |
| 실제 로컬 DB | 분석 안 된 최근 25판(1,458수)을 깊이 18, 엔진 2개, 동시 2건으로 분석. 18분 45초, 실패 0. 기존 분석 25판은 그대로. 포지션 9개는 15초 제한에 걸려 깊이 18 전의 평가를 썼다 |

큐가 꽉 찼을 때와 엔진 자리 양보는 단위 테스트(`PuzzleGenerationWorkerTest`, `AnalysisActivityTest`, `GeneratePuzzlesServiceTest`)로만 확인했다.

## 알려진 점

- 제거한 `POST /api/games/{gameId}/analysis`를 부르면 405가 아니라 **500**이 온다. `GlobalExceptionHandler`의 `Exception` 처리기가 Spring의 "없는 메서드" 예외까지 500으로 바꾸기 때문이다. 이 API만이 아니라 모든 경로가 그렇고 이번 변경 전부터 있던 동작이라 고치지 않았다.
