# shared

## 역할

도메인에 속하지 않는 **공통 인프라/유틸**. 전역 예외 처리, ID 생성, jOOQ DSLContext 설정, 페이징 결과 타입을 제공한다. 특정 바운디드 컨텍스트에 종속되지 않는다.

## 주요 구성요소

| 파일 | 역할 |
| --- | --- |
| `config/JooqConfig.kt` | `DSLContext` 빈(`DSL.using(SQLDialect.POSTGRES)`). 연결은 들지 않고 SQL 생성만 — 실행은 R2DBC `DatabaseClient` |
| `config/IdGeneratorConfig.kt` | `SnowflakeIdGenerator` 빈 등록 |
| `id/SnowflakeIdGenerator.kt` | 64비트 Snowflake ID(timestamp + machineId + sequence). 커스텀 epoch, `@Synchronized`로 스레드 안전 |
| `domain/PagedResult.kt` | 페이징 결과(`content`, `page`, `size`, `totalElements`, `totalPages`) + `hasNext`/`hasPrevious` 계산 |
| `domain/ClientNetwork.kt`, `web/ClientNetworks.kt` | 요청 IP를 한 사용자로 볼 네트워크로 묶는다(IPv6는 /64). 분석 한도와 로그인·메일 제한이 함께 쓴다 |
| `exception/Exceptions.kt` | 커스텀 예외 계층 정의 |
| `exception/ErrorResponse.kt` | 에러 응답 DTO(`status`, `error`, `message`, `timestamp`) |
| `exception/GlobalExceptionHandler.kt` | `@RestControllerAdvice` — 예외 → HTTP 상태 + `ErrorResponse` 매핑 |
| `resilience/InfraStoreProperties.kt` | `@ConfigurationProperties("chessriend.infra")` — `store=local\|redis` 전환, 로컬/Redis 캐시 TTL·크기 설정 |
| `resilience/RateLimiter.kt` (+ `LocalRateLimiter`, `RedisRateLimiter`) | 키 기반 Rate Limiter 추상화 (로컬: Caffeine 고정 윈도우 / 프로덕션: Reactive Redis Lua 스크립트 원자 처리, 장애 시 fail-open) |
| `resilience/DistributedLock.kt` (+ `LocalDistributedLock`, `RedisDistributedLock`) | 토큰 검증 기반 락 추상화 (로컬: 인메모리 `ConcurrentHashMap` / 프로덕션: Redis `SET NX PX` + Lua 토큰 비교 해제) |
| `resilience/Cooldown.kt` (+ `LocalCooldown`, `RedisCooldown`) | 키별 쿨다운 — 성공한 뒤 일정 시간 같은 키로 다시 못 하게 막는다(`remaining`·`start`). 로컬: Caffeine(항목마다 끝나는 시각) / 프로덕션: Redis `SET … PX` + `PTTL`, 장애 시 fail-open |
| `resilience/CircuitBreaker.kt` | 코루틴 친화적 3-상태(`CLOSED`/`OPEN`/`HALF_OPEN`) 서킷 브레이커 (`CancellationException` 비집계) |
| `resilience/ResilienceConfig.kt` | `InfraStoreProperties` 활성화 및 `Clock` 빈 등록 |

## 예외 처리 (전역)

서비스는 커스텀 예외를 throw하고, 컨트롤러는 try-catch 없이 통과시킨다. `GlobalExceptionHandler`가 한곳에서 매핑한다.

| 예외 | HTTP | 로그 레벨 |
| --- | --- | --- |
| `NotFoundException`(↳ `GameNotFoundException`, `GameAnalysisNotFoundException`, `FolderNotFoundException`, `PuzzleNotFoundException`, `PatchNoteNotFoundException`) | 404 | debug |
| `IllegalArgumentException`(↳ `SignupCodeMismatchException`) | 400 | debug |
| `ServerWebInputException`(본문이 비었거나 필수 값이 빠짐) | 400 | debug |
| `UnauthorizedException`(↳ `SocialLoginRejectedException`, `InvalidCredentialsException`) | 401 | debug |
| `ConflictException`(↳ `DuplicateFolderNameException`, `ImportAlreadyInProgressException`) | 409 | warn |
| `GoneException`(↳ `SignupUnavailableException`, `PasswordResetUnavailableException`) | 410 | debug |
| `TooManyRequestsException`(↳ `ImportCooldownException`, `AnalysisLimitExceededException`, `LoginBlockedException`, `MailRequestLimitException`) | 429 + `Retry-After` | info |
| `ExternalApiRateLimitException` | 429 | warn |
| `ExternalApiUserNotFoundException` | 404 | — |
| `ExternalApiException`(↳ `ExternalApiCircuitOpenException`) | 502 | error |
| `UnsupportedGameSourceException` | 400 | — |
| `EngineTimeoutException` | 504 | warn |
| `EngineException`(↳ `EngineUnavailableException`, `EngineBusyException`) | 503 | error |
| `MailDeliveryException` | 503 | error |
| `Exception`(catch-all) | 500 | error |

로그인하지 않은 요청의 401과 CSRF 403은 컨트롤러에 닿기 전에 `user/adapter/in/security/SecurityErrorResponder`가 같은 `ErrorResponse` 모양으로 보낸다. 구글 콜백에서 난 `SocialLoginRejectedException`은 `/login?error=google`로 돌려보낸다.

> 위 표의 HTTP/로그 레벨은 `Exceptions.kt`·`GlobalExceptionHandler.kt`를 변경하면 함께 갱신할 것.

## 데이터 접근

- `JooqConfig`만 데이터 계층과 연관(DSLContext 제공). 실제 쿼리 실행은 `game/adapter/out/persistence`가 담당.

## 변경 시 주의사항

- **Snowflake**: 다중 인스턴스로 확장하면 `machineId`를 인스턴스마다 다르게 줘야 ID 충돌이 없다(현재 단일 서버 기준 기본값).
- **새 예외 추가 시**: `Exceptions.kt`에 정의 + `GlobalExceptionHandler`에 핸들러 추가를 짝으로. 핸들러 없는 커스텀 예외는 catch-all로 500이 된다.
- **`LocalRateLimiter`**: 2시간보다 긴 윈도우는 받지 않는다. 안 쓰는 기록을 2시간 뒤에 지우므로 더 길면 센 횟수가 사라진다.
- **`PagedResult`**: `page`는 0-indexed. `hasNext = page < totalPages - 1`. 프론트 `PagedResponse`와 필드가 대응한다.
