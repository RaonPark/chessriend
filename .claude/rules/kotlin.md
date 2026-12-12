---
paths:
  - "src/**/*.kt"
---

# Kotlin Conventions

## Null Safety

- `requireNotNull()` > `!!` — Why: `!!`는 코드 리뷰에서 무조건 리젝
- `?.let {}` for null-safe chaining > `if (x != null)`
- Elvis operator `?:` for defaults

```kotlin
// ✅
user?.let { save(it) }
requireNotNull(id) { "ID required" }

// ❌
id!!
if (user != null) save(user)  // use ?.let when chaining
```

## Coroutines

- `CancellationException`: if caught, MUST rethrow — Why: 삼키면 코루틴 취소 전파 깨짐
- `ensureActive()` in long-running loops
- Parallel: `coroutineScope { async {} }`, sequential: plain `suspend fun`
- `withContext(Dispatchers.IO)` for blocking calls

```kotlin
// ✅
coroutineScope {
    val a = async { fetchA() }
    val b = async { fetchB() }
    Result(a.await(), b.await())
}

// ❌
GlobalScope.launch { ... }
async { fetchA() }.await()  // just use suspend fun
```

## Logging

- `kotlin-logging` with top-level property — Why: 파일별 로거로 Loki에서 패키지/클래스 단위 필터링 가능
- Lambda style `log.info { "..." }` — Why: 비활성 레벨에서 문자열 조립 비용 생략
- Flow 관측: `onStart`/`onCompletion` for side-effect-free observability

```kotlin
// ✅
private val log = KotlinLogging.logger {}

log.info { "Game imported: source=$source, saved=$count" }
log.error(ex) { "Import failed for $username" }

// ❌
companion object : KLogging()  // legacy pattern
log.info("Imported {} games", count)  // placeholder style
```

## Visibility & Style

- `internal` > `public` by default — Why: 모듈 외부 노출 최소화
- Named arguments when 2+ parameters of same type
- `data object` for singletons needing toString
- `sealed class/interface` for exhaustive `when`, minimize `else` branches

## Constants

- 상수는 **그 값을 소유한 클래스 옆에** 둔다. `*Constants` 객체로 모으지 않는다 — Why: 값이 쓰이는 로직과 떨어지면 바꿀 때 영향 범위를 놓친다
  - 도메인 규칙의 임곗값 → 그 규칙의 `object` (`MoveClassifier.BRILLIANT_WIN_TOLERANCE`, `PuzzleRules.MIN_UNIQUE_GAP`)
  - 엔티티 제약 → 엔티티의 `companion object` (`Folder.MAX_NAME_LENGTH`, `GameNote.MAX_MEMO_LENGTH`)
  - 한 클래스 안에서만 쓰면 `private const val` (`TimeControl.ONE_DAY_SECONDS`)
  - HTTP 헤더 이름 등 웹 관련 값 → 어댑터 (`PuzzleController.VISITOR_HEADER`). `domain/`에 두면 헥사고날 위반
- 다른 클래스의 값이 필요하면 복사하지 말고 참조한다

```kotlin
// ✅ 참조 (game/adapter/out/chess/ChesslibAdapter.kt — 기물 점수는 MoveClassifier 것을 쓴다)
java.lang.Long.bitCount(board.getBitboard(Piece.make(side, type))) * MoveClassifier.pieceValue(type.toKind())

// ❌ 같은 값을 다른 곳에 다시 적기
val values = mapOf(PieceType.PAWN to 1, PieceType.KNIGHT to 3, PieceType.BISHOP to 3, PieceType.ROOK to 5, PieceType.QUEEN to 9)
```

- 프론트에도 같은 값·enum이 있으면 `be-fe-sync.md`

## Type Selection

| 타입 | 언제 | 예 |
|---|---|---|
| `object` | 상태 없는 도메인 규칙과 그 임곗값 | `MoveClassifier`, `PuzzleRules` |
| `enum class` | 고정된 선택지(DB 저장·API 응답·유한한 분류). 항목마다 값이 필요하면 생성자 프로퍼티 | `GameSource`, `RatingBand(min, max)` |
| `sealed interface` | **기본.** 하위 타입마다 데이터 모양이 다른 상태(ADT) | `AnalysisProgress` |
| `sealed class` | 하위 타입이 공통 프로퍼티·생성자 초기화 로직을 공유해야 할 때만 | 지금은 없음 |

```kotlin
// ✅ game/domain/analysis/AnalysisProgress.kt
sealed interface AnalysisProgress {
    data class Progress(val current: Int, val total: Int) : AnalysisProgress
    data class Completed(val analysis: GameAnalysisData) : AnalysisProgress
}
```
