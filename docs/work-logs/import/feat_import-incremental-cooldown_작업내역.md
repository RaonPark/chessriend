# 가져오기 — 새 게임만 가져오기 + 가져오기 쿨다운 (`feat/import-incremental-cooldown`)

> 이후 변경: 「마지막 게임 다음부터 오래된 순으로 이어 받기」는 2026-12-31에 버렸다. 기간이 없으면 최신 N판만 확인한다. 쿨다운은 그대로다. [fix_import-latest-games_작업내역.md](fix_import-latest-games_작업내역.md)

- **날짜**: 2026-12-12
- **브랜치**: `feat/import-incremental-cooldown` (from `main`, PR #42 머지 뒤)
- **영역**: `import`

---

## 배경

- 다 가져온 뒤 다시 가져오면 **전체 기록을 처음부터 다시 받았다**. `max`를 리체스에 넘기지 않고 중복을 거른 뒤에 세기 때문에, 새 게임이 없으면 리체스 스트림이 끝까지 가고 chess.com은 월별 아카이브를 전부 받는다
- 같은 이유로 화면의 "최근 50경기"가 이름과 다르게 동작했다. 다 가져온 뒤 다시 누르면 그다음 오래된 50판을 가져왔다
- 리체스 API 문서는 "요청은 한 번에 하나만, 429를 받으면 대개 1분 기다리면 된다"고 한다. 같은 닉네임을 연달아 가져오면 서버 IP가 제한될 수 있다 → OP.GG의 전적 갱신처럼 가져오기에 쿨다운을 건다

## 정한 것 (2026-12-12 사용자 결정)

| 항목 | 결정 | 이유 |
| --- | --- | --- |
| 기간 없이 가져오기 | 이 (플랫폼, 닉네임)으로 **마지막으로 저장한 게임 이후만** 가져온다. 예전 게임은 기간을 골라서 가져온다 | 다시 가져올 때 새 게임 몇 판만 받는다. "최근 N경기"가 이름 그대로 동작한다 |
| 쿨다운 시간 | **60초** (`chessriend.import.cooldown-seconds`) | "방금 둔 판을 바로 복기"가 핵심이라 길면 답답하다 |
| 쿨다운 범위 | 키는 **(플랫폼, 닉네임)**. 가져오기에 **성공한 뒤에만** 걸고, **기간을 골라 가져올 때도 적용**한다 | Rate Limit 용도. 기간을 빼면 기간을 넓게 골라 우회할 수 있다. 닉네임 오타(404)·외부 API 오류 뒤에는 바로 다시 시도할 수 있어야 한다 |

## 계약

### DB

새 테이블·컬럼 없음. `games`에서 `source`와 `lower(owner_username)`(대소문자 무시)로 `max(played_at)`를 읽는다.

- `played_at`은 리체스가 `createdAt`(리체스 `since` 필터와 같은 기준), chess.com은 `end_time`이다

### API

| 엔드포인트 | 요청 | 응답 (null 허용) | 에러 |
| --- | --- | --- | --- |
| `GET /api/games/import` (동작 변경) | 그대로. `since`·`until`이 **둘 다 없으면** 서버가 `since`를 마지막 저장 게임 시각으로 채운다 | 그대로 (SSE) | **새 429** `ImportCooldownException` + `Retry-After` 헤더 (같은 플랫폼·닉네임 가져오기가 성공한 지 60초 안) |
| `GET /api/games/import/status` (새) | `source`, `username` 필수 | `latestGameAt: string \| null` (ISO-8601, 가져온 게임이 없으면 null), `cooldownRemainingSeconds: number` (0이면 바로 가져올 수 있음) | 400 (잘못된 `source`) |

- 상태 API를 따로 두는 이유: 가져오기 화면은 `EventSource`로 받는데, `EventSource`는 HTTP 상태와 에러 본문을 읽지 못한다. 429를 받아도 화면에는 "사용자명을 확인해주세요"가 뜬다. 상태 API로 누르기 전에 쿨다운을 알고 버튼을 끈다

### 도메인 · 포트 · 공용

| 위치 | 추가 |
| --- | --- |
| `game/domain/ImportStatus` | `latestGameAt: Instant?`, `cooldownRemaining: Duration` |
| `game/port/in/ImportGameUseCase` | `getImportStatus(source, username): ImportStatus` |
| `game/port/out/GameRepository` | `findLatestPlayedAt(source, ownerUsername): Instant?` |
| `shared/resilience/Cooldown` | `remaining(key): Duration`, `start(key, ttl)`. local: Caffeine(항목마다 만료) / redis: `SET … PX` + `PTTL`, Redis 장애 때는 fail-open(쿨다운 없음으로 본다) |
| `shared/exception` | `TooManyRequestsException`(새 상위 분류, 429 + `Retry-After`) ↳ `ImportCooldownException` |

### BE↔FE 값

새 enum 없음. 프론트 `ImportStatus` 타입은 `ImportStatusResponse`와 필드가 같다.

### 화면 (가져오기 — 기존 화면 수정이라 시안 없음)

| 상황 | 표시 |
| --- | --- |
| 닉네임 입력이 0.4초 멈춤 | 상태 조회 |
| 가져온 게임이 있음 | 닉네임 아래: 「기간을 고르지 않으면 {마지막 게임 시각} 이후 게임만 가져옵니다.」 |
| 쿨다운 중 | **가져오기 시작** 버튼을 끄고 「{N}초 뒤에 다시 가져올 수 있습니다.」 — 1초마다 줄어든다 |
| 가져오기가 끝나거나 실패 | 상태를 다시 조회 |

### 추가 결정 — 오래된 순으로 이어 받기 (2026-12-13, 검증 중 발견)

새 게임이 고른 경기 수보다 많으면(예: 새 게임 80판에 「최근 50경기」) 최신부터 받는 방식에서는 최신 50판만 들어오고, 마지막 게임 시각이 그 끝으로 옮겨가 **사이 30판을 다시는 받지 못했다**(기간 지정으로만 채울 수 있음). 세 안을 보여 주고 사용자가 골랐다.

| 안 | 결과 |
| --- | --- |
| **오래된 것부터 이어 받기 (채택)** | 기간 없이 가져올 때만 마지막 게임 다음부터 오래된 순으로 N판. 다시 누르면 이어서 받아 빈틈이 없다. 새 게임이 N판보다 많으면 가장 최근 판은 몇 번 더 눌러야 들어온다(누를 때마다 1분 쿨다운) |
| 개수 무시하고 다 받기 | 빈틈은 없지만 오래 안 가져왔으면 한 번에 수백 판 |
| 지금대로 두기 | 최신 N판만, 빠진 판은 기간 지정으로 |

- `GameFetchCriteria.oldestFirst` — 리체스는 `sort=dateAsc`(실제 API로 오래된 순 응답 확인: `since` 2021-01-01에서 2021-01-10 게임부터), chess.com은 아카이브·월 안의 게임을 받은 순서(오래된 순) 그대로
- 기간을 고르면 지금처럼 최신부터
- 화면: 이어 받기일 때 경기 수 안내를 「마지막으로 가져온 게임 다음부터 순서대로 가져옵니다. 더 남아 있으면 다시 가져올 때 이어서 받습니다.」로 바꾼다. 버튼 이름(**최근 10경기** 등)은 그대로 두었다
- 테스트: 새 게임 3판·`max=2` → 첫 가져오기 1·2번, 다음 가져오기 3번(빈틈 없음), 리체스 `sort=dateAsc` 전달·기본은 `sort` 없음, chess.com 오래된 순(03월 → 04월, 달 안 5일 → 25일)
- 용어집: **기간 지정**, **가져오기 시작**을 가져오기 줄에 더했다(사용자 결정)

## 이번 범위가 아닌 것

- 소스별 동시 요청 제한 — 로그인 이후
- 포지션 평가 캐시 키에 엔진 버전 넣기 — 새 V12 마이그레이션으로 따로
- 가져오기 오류 문구 구분 — 지금은 어떤 오류든 「Import 중 오류가 발생했습니다. 사용자명을 확인해주세요.」

---

## 구현

### 백엔드

| 무엇 | 왜 |
| --- | --- |
| `ImportGameService` — 락을 잡은 **안에서** 쿨다운 확인 → 기간이 없으면 `since = findLatestPlayedAt` → 가져오기 → `emitAll`이 정상으로 끝나면 `cooldown.start` → 락 해제 | 쿨다운을 락 해제 **전에** 걸고 확인도 락 안에서 하므로, 앞 가져오기가 끝나는 순간에 들어온 요청도 틈 없이 막힌다. 외부 API 오류·닉네임 오타·사용자 중단(구독 취소)은 예외로 빠져 쿨다운을 걸지 않는다 |
| 락 키와 쿨다운 키를 같은 `import:{SOURCE}:{lower(username)}`로 | 같은 대상을 가리키는 두 장치가 대소문자 규칙까지 같아야 한다. 저장소 안에서는 접두어(`chessriend:lock:` / `chessriend:cooldown:`)로 나뉜다 |
| `since`는 마지막 게임 시각 그대로(경계 포함) | 1ms를 더하면 같은 시각의 다른 게임을 놓칠 수 있다. 경계의 그 게임은 다시 받지만 중복 검사에서 걸러진다 |
| `getImportStatus` — `PGN`처럼 온라인 가져오기가 없는 소스는 400, 빈 닉네임 400 | 가져오기와 같은 검증 |
| `shared/resilience/Cooldown` + `LocalCooldown`(Caffeine) / `RedisCooldown` | 락·리미터와 같은 `chessriend.infra.store` 전환. 로컬은 값에 **끝나는 시각**을 두고 `Clock`으로 계산한다 — Caffeine 만료는 치우기용이라 늦어도 결과가 맞고, 테스트에서 시계를 움직일 수 있다. Redis는 `SET … PX` / `PTTL`, 장애 때 fail-open(리미터와 같은 판단: 쿨다운이 잠깐 안 걸리는 편이 가져오기가 막히는 것보다 낫다) |
| `TooManyRequestsException`(새 상위 분류) ↳ `ImportCooldownException` + 핸들러가 `Retry-After` 헤더 | 외부 API가 준 429(`ExternalApiRateLimitException`, 502 계열 상속)와 "우리 서버가 막는 429"를 나눈다. 로그인 뒤 다른 쿨다운·제한도 이 분류에 붙인다 |
| `ImportStatus.cooldownRemainingSeconds`는 초를 **올려** 센다 | 0.2초 남았을 때 0을 알리면 화면이 버튼을 켜고, 누르면 막힌다 |
| `GamePersistenceAdapter.findLatestPlayedAt` — `ORDER BY played_at DESC LIMIT 1` | `max()`는 게임이 없을 때 null 한 행을 돌려줘 R2DBC `map`에서 null을 다뤄야 한다. 행이 없으면 `awaitSingleOrNull`로 끝난다 |
| `ChessComClient.matchesCriteria` — `end_time`으로 `since`·`until`을 게임마다 비교 | 아카이브는 월 단위로만 고른다. 새 게임만 가져오기에서 `since`가 달 중간이면 그 달의 예전 게임이 섞였다(중복 검사가 거르지만, 지운 게임은 다시 들어온다). 기간 지정의 같은 문제도 함께 고쳐진다 |
| `chessriend.import.cooldown-seconds`(기본 60, `ImportProperties`) | 설정으로 바꿀 수 있게. 0 이하는 시작할 때 거절 |

### 프론트

| 무엇 | 설명 |
| --- | --- |
| `useImportStatus(source, username)` | 닉네임 입력이 0.4초 멈추면(`useDebouncedValue`) `GET /api/games/import/status`. 응답을 받은 순간 `cooldownEndsAt = Date.now() + 초`를 붙여 캐시에 둔다(절대 시각이라 캐시에서 다시 꺼내도 맞다). `useSecondsLeft`가 1초마다 줄여 세되 서버 값을 넘지 않는다(`secondsLeft`). 입력 중(아직 조회 안 한 닉네임)이거나 조회가 실패하면 상태 없음 → 버튼을 막지 않는다(서버가 막는다). `staleTime: 0` — 다른 탭에서 가져왔을 수 있다 |
| `useGameImport` | 끝나거나 실패하면 `gameKeys.importStatuses()` 무효화 → 남은 초·마지막 게임 시각을 다시 받는다 |
| `ImportPage` | 닉네임 아래 「기간을 고르지 않으면 {2026년 12월 11일 오후 09:47} 이후 게임만 가져옵니다.」(가져온 게임이 있을 때만), 쿨다운 중 **가져오기 시작** 비활성 + 옆에 「N초 뒤에 다시 가져올 수 있습니다.」(`role="status"`). 제출 함수도 쿨다운이면 멈춘다 |
| `shared/hooks/useDebouncedValue` | 공용 훅. 지연 시간 동안 값이 안 바뀌면 그 값을 돌려준다 |
| 남은 초 계산에서 렌더 중 `Date.now()`를 부르지 않는다 | `now` 상태를 0으로 시작하고 첫 틱(`setTimeout 0`)과 1초 틱에서만 갱신한다. 0으로 시작해도 서버 값으로 막혀 「60초」가 먼저 보인다(react-hooks 순수성 규칙) |

## 변경 파일

- 백엔드: `game/domain/ImportStatus.kt`(새), `game/port/in/ImportGameUseCase.kt`, `game/port/out/GameRepository.kt`, `game/application/ImportGameService.kt`·`ImportProperties.kt`(새), `game/adapter/out/persistence/GamePersistenceAdapter.kt`, `game/adapter/out/client/ChessComClient.kt`, `game/adapter/in/web/GameController.kt`·`GameResponse.kt`(`ImportStatusResponse`), `shared/resilience/Cooldown.kt`·`LocalCooldown.kt`·`RedisCooldown.kt`(새), `shared/exception/Exceptions.kt`·`GlobalExceptionHandler.kt`, `application.yml`
- 프론트: `features/game/types/game.ts`(`ImportStatus`), `api/gameApi.ts`(`fetchImportStatus`), `api/queryKeys.ts`(`importStatuses`·`importStatus`), `hooks/useImportStatus.ts`(새), `hooks/useGameImport.ts`, `components/ImportPage.tsx`, `shared/hooks/useDebouncedValue.ts`(새), `test/mocks/handlers.ts`(상태 기본 응답)
- 테스트: `ImportGameServiceTest`(+12: 새 게임만 3, 쿨다운 6, 상태 4 — 쿨다운이 테스트끼리 막지 않도록 `beforeEach`에서 새로 만들고 호출 기록만 지운다), `ImportStatusTest`(새), `ResilienceUnitTest`(+`LocalCooldown` 3), `RedisResilienceTest`(+`RedisCooldown` 3), `ChessComClientTest`(+2), `GamePersistenceAdapterTest`(+2), `GameControllerTest`(+2: 상태 응답, 429 + `Retry-After`), 프론트 `useDebouncedValue`·`useImportStatus`(새), `ImportPage`(+3), `useGameImport`(+2)
- 문서: `src/README.md`, `shared/README.md`, `game/application|port|domain/README.md`, `frontend/README.md`, `docs/architecture.md`, `docs/guide.md`, `.claude/rules/spring.md`(예외 표), `.claude/rules/playwright.md`(가져오기 상태·쿨다운), 패치 노트 `docs/patch-notes/2026-12-13_import-incremental-cooldown.md`(1.4.1)

## 검증 (2026-12-13)

| 단계 | 돌린 것 | 결과 |
| --- | --- | --- |
| 백엔드 단위 | `ImportGameServiceTest`·`ImportStatusTest`·`ResilienceUnitTest`·`RedisResilienceTest`·`ChessComClientTest`·`LichessClientTest` | 22·2·8·8·9·9 통과 (이어 받기 반영 후) |
| 백엔드 통합 | `GamePersistenceAdapterTest`(Testcontainers)·`GameControllerTest` | 23·13 통과. 처음에 새 테스트가 공유 DB에 chess.com 게임을 저장해 "chess.com 0개"를 전제한 기존 테스트 2개가 깨졌다 → 저장 없이 조회만으로 플랫폼 구분을 확인하게 고쳤다 |
| 프론트 | `pnpm test:run src/features/game src/shared/hooks` · `pnpm lint` · `pnpm build` | 345 통과 · 경고 0 · 성공 |
| 실서버 | 이 브랜치를 8082·5174로 띄워(사용자의 8081 IDE 서버는 그대로) chess.com `huinari` | 닉네임 입력 → 「2026년 12월 11일 오후 09:47 이후 게임만 가져옵니다.」 → 가져오기: 로그 `since=2026-12-11T12:47:55Z`, 새 게임 12개 저장 → 버튼 꺼지고 「59초 뒤에…」 → 새로고침 후 `HUINARI`로 입력해도 「48초 뒤에…」. SSE 직접 호출: 기간을 골라도·대소문자가 달라도 429 + `Retry-After: 60`. 상태 API `PGN` 400, 없는 닉네임 `latestGameAt: null`. 콘솔 오류 0, 상태 요청은 입력 1번 + 가져오기 뒤 1번 |

## 알려진 한계

- **리체스 장기 대국**: 리체스의 `since`는 대국 **시작** 시각 기준이다. 지난번 가져올 때 진행 중이던(그래서 받지 못한) 통신 대국이 그 뒤 끝나도, 그보다 늦게 시작한 게임을 이미 가져왔다면 새 게임만 가져오기로는 받지 못한다 → **기간 지정**으로 가져온다
- `findLatestPlayedAt`의 `lower(owner_username)`은 인덱스(`owner_username`)를 타지 않는다. 지금 데이터 규모(닉네임별 수백 판)에서는 문제없다. 커지면 `lower(owner_username)` 함수 인덱스를 새 마이그레이션으로
- `GamePersistenceAdapter`의 기존 `!!`(행 매핑)는 이번 범위 밖이라 두었다. 새 조회는 `requireNotNull`
