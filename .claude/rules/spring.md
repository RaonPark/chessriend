---
paths:
  - "src/**/*.kt"
---

# Spring WebFlux + Coroutines

## Controller

- `suspend fun` returning domain/DTO directly — Why: Spring Boot 4.x 코루틴 네이티브 지원
- `Flow<T>` for streaming (Spring auto-converts to Flux)
- NO `Mono<T>`, `ResponseEntity` wrapping, try/catch in controllers
  - 유일한 예외: `shared/exception/GlobalExceptionHandler`는 상태 코드를 정해야 해서 `ResponseEntity<ErrorResponse>`를 쓴다. 이 파일을 고칠 때 `kotlin-conventions` 훅의 `ResponseEntity` 경고는 무시한다(다른 곳으로 옮기지 말 것)
- 오래 걸리는 작업은 SSE: `fun xxx(...): Flow<ServerSentEvent<Any>>` + `produces = [MediaType.TEXT_EVENT_STREAM_VALUE]` (예: `GET /api/games/import`, `GET /api/games/{gameId}/analysis/run`). `suspend`가 아닌 일반 `fun`이 `Flow`를 반환한다

```kotlin
// ✅
@GetMapping("/{id}")
suspend fun getGame(@PathVariable id: Long): GameDetailResponse =
    GameDetailResponse.from(getGameUseCase.getGame(id))

// ❌
fun getGame(id: Long): Mono<GameDetailResponse>
fun getGame(id: Long): ResponseEntity<GameDetailResponse>
```

## DI

- Constructor injection only, NO `@Autowired` field injection
- Inject Port interfaces, not implementations

## WebClient

- `awaitBody<T>()`, `bodyToFlow<T>()` coroutine extensions
- `.block()` is forbidden

## Exception Handling

- Service: `throw CustomException(...)` — NEVER return `ResponseEntity`
- Controller: NO try/catch. Just return service results.
- `@RestControllerAdvice` + `@ExceptionHandler` for centralized handling
- Custom exceptions in `shared/exception/`

| Exception | HTTP Status |
|-----------|-------------|
| `NotFoundException` (↳ `GameNotFoundException`, `GameAnalysisNotFoundException`, `FolderNotFoundException`, `PuzzleNotFoundException`, `PatchNoteNotFoundException`) | 404 |
| `ExternalApiUserNotFoundException` | 404 |
| `IllegalArgumentException` (`require()` 실패 포함 — 예: `VisitorId.parse`, `PatchVersion.parse`. ↳ `SignupCodeMismatchException`, `PasswordMismatchException`), `UnsupportedGameSourceException`, `ServerWebInputException`(읽을 수 없는 본문) | 400 |
| `UnauthorizedException` (↳ `SocialLoginRejectedException` ↳ `EmailLoginRequiredException`, `InvalidCredentialsException`) — 로그인 필요. 보안 필터가 막은 401·403은 `user/adapter/in/security/SecurityErrorResponder`가 보낸다 | 401 |
| `ConflictException` (↳ `DuplicateFolderNameException`, `ImportAlreadyInProgressException`, `EmailAlreadyRegisteredException`) | 409 |
| `GoneException` (↳ `SignupUnavailableException`, `PasswordResetUnavailableException`) — 만료됐거나 이미 쓴 코드·링크 | 410 |
| `TooManyRequestsException` (↳ `ImportCooldownException`, `AnalysisLimitExceededException`, `LoginBlockedException`, `MailRequestLimitException`, `SignupCodeLimitException`) — 응답에 `Retry-After` 헤더 | 429 |
| `ExternalApiRateLimitException` | 429 |
| `ExternalApiException` (↳ `ExternalApiCircuitOpenException`) | 502 |
| `EngineException` (↳ `EngineUnavailableException`, `EngineBusyException`) | 503 |
| `MailDeliveryException` | 503 |
| `EngineTimeoutException` | 504 |
| `Exception` (catch-all) | 500 |

> 매핑 정의: `shared/exception/GlobalExceptionHandler.kt`, 예외 클래스: `shared/exception/Exceptions.kt`. 새 예외는 위 상위 클래스(`NotFoundException`/`ConflictException`/`TooManyRequestsException`/`ExternalApiException`/`EngineException`)를 상속하면 핸들러 추가 없이 매핑된다. 새 상위 분류를 만들 때만 핸들러를 추가한다(없으면 catch-all 500).

```kotlin
// ❌ NEVER
fun getGame(gameId: String): ResponseEntity<GameResponse> { ... }
throw NoSuchElementException("Game not found")  // use custom exception
```

## DTO Mapping

```kotlin
// Domain → DTO: companion object { fun from() }
data class GameResponse(...) {
    companion object {
        fun from(game: Game): GameResponse = GameResponse(...)
    }
}

// DTO → Domain: fun toDomain()
data class AnnotationRequest(...) {
    fun toDomain(): GameAnnotation = GameAnnotation(...)
}
```

## Jackson

- Import: **`tools.jackson.databind.ObjectMapper`** (Jackson 3.x / `tools.jackson` 패키지 — `jackson-module-kotlin`). `com.fasterxml.jackson`(2.x) 아님
- `objectMapper.readValue(json, T::class.java)` for typed deserialization
- `JsonNode` only for flexible external API responses
- NO manual casting: `as Map<String, Any?>`
