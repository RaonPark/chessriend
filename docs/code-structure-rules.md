# Chessriend 코드 구조 · 상수 · 테스트 규칙 (초안)

> DDD + 헥사고날 아키텍처를 기본 틀로 하되, **AI와 사람이 함께 일관된 코드를 유지할 수 있도록** 패키지 구조, 상수/Enum, 프론트엔드 구조, 테스트 기준을 정리한 초안입니다.
> 검토 후 확정되면 `.claude/rules/` 및 최소한의 `.claude/hooks/`에 반영합니다.

---

## 1. Backend 구조 (DDD + 헥사고날)

### 1-1. 도메인별 분리 원칙
- 기본 아키텍처는 **DDD 바운디드 컨텍스트 + 헥사고날(Ports & Adapters)** 을 따른다.
- 새 컨텍스트는 `game/`처럼 `domain/`만 하위 패키지로 나누고 `port/`·`application/`·`adapter/`를 평면으로 쌓는 방식이 아니라, **컨텍스트 단위로 레이어를 통째로 따로 둔다**.

```text
org.raonpark.chessriend/
├── shared/                    # 공통 예외, 설정, ID 생성기, 공용 값 객체(PagedResult 등). 어떤 컨텍스트도 import하지 않는다
├── jooq/                      # jOOQ 생성 코드 (패키지만 여기. 소스는 build/generated-src/jooq, 직접 수정 금지)
├── game/                      # 게임·분석·폴더·퍼즐 (기존 컨텍스트, 그대로 둔다)
├── {context}/                 # 예: achievement/, user/ (새 바운디드 컨텍스트)
│   ├── domain/                # 애그리거트, 엔티티, 값 객체, 도메인 서비스, Enum (외부 프레임워크 금지)
│   ├── port/
│   │   ├── in/                # UseCase 인터페이스
│   │   └── out/               # Repository, 외부 Client, Engine, 다른 컨텍스트 데이터를 읽는 Reader 인터페이스
│   ├── application/           # UseCase 구현체 (@Service), 트랜잭션/흐름 조율
│   └── adapter/
│       ├── in/web/            # Controller, Request/Response DTO
│       └── out/
│           ├── persistence/   # jOOQ DSL + R2DBC DatabaseClient (읽기·쓰기 모두, 1-4)
│           └── client/ …      # 외부 API·엔진 등 (필요한 컨텍스트만. game/에는 engine/, chess/도 있음)
```

- **점진적 적용**: 기존 `game/`은 옮기지 않는다. `game/` 안의 `analysis`·`puzzle`도 게임 데이터의 한 측면이라 그대로 둔다(1-2 기준). 이 구조는 새 컨텍스트부터 적용한다.

### 1-2. 새 기능을 둘 곳: `game/` 안 vs 최상위 컨텍스트

| 조건 | 둘 곳 | 예 |
|---|---|---|
| 자기 테이블과 자기 화면이 있고, `game`이 이 기능을 몰라도 동작한다 | 최상위 컨텍스트 | `achievement/`, `user/`, `collection/` (`docs/achievements_catalog.md` Part D) |
| 게임 데이터의 한 측면이다. 게임 없이는 의미가 없고 게임 로직과 직접 맞물린다 | `game/` 안 (`game/domain/` 하위 패키지) | `analysis`(수 분류), `puzzle`(`PuzzleRules`가 `MoveClassifier`를 직접 쓰고, `puzzles`가 `games`에 FK) |

- 어느 쪽인지 애매하면 정하기 전에 묻는다.

### 1-3. 컨텍스트 간 참조

**다른 컨텍스트의 코드는 import하지 않는다.** `domain/`·`port/`·`application/`·`adapter/` 모두 해당한다. 여러 컨텍스트가 함께 의존할 수 있는 것은 `shared/`와 jOOQ 생성 코드(`org.raonpark.chessriend.jooq`)뿐이다.

다른 컨텍스트의 데이터가 필요하면 이렇게 한다.
1. 자기 `port/out`에 필요한 만큼만 조회 인터페이스를 정의한다.
2. 자기 `adapter/out/persistence/`가 그 테이블을 jOOQ로 직접 읽고, 결과를 **자기 `domain/` 모델로** 바꿔 돌려준다.
3. 다른 컨텍스트의 테이블은 **읽기만** 한다. INSERT·UPDATE·DELETE는 그 테이블을 소유한 컨텍스트만 한다.

```kotlin
// ❌ 다른 컨텍스트 코드를 import
import org.raonpark.chessriend.game.domain.Game
import org.raonpark.chessriend.game.port.`in`.GetGameUseCase

// ✅ achievement/port/out/GameRecordReader.kt — 업적 판정에 필요한 만큼만
interface GameRecordReader {
    suspend fun countImportedGames(): Long
}

// ✅ achievement/adapter/out/persistence/GameRecordPersistenceAdapter.kt
import org.raonpark.chessriend.jooq.tables.references.GAMES   // 생성 코드는 허용
// GAMES를 jOOQ로 SELECT만 하고, 결과는 achievement/domain 타입으로 돌려준다
```

- 두 컨텍스트가 같은 값 객체·enum을 써야 하면(예: `GameSource`) 복사하지 말고 `shared/domain/`으로 옮긴다.
- 다른 컨텍스트의 테이블을 읽으므로 그 스키마에 의존하게 된다. `games` 컬럼을 바꾸면 jOOQ를 다시 생성할 때 그 테이블을 읽는 다른 컨텍스트 어댑터가 컴파일 오류로 드러나니, 마이그레이션과 함께 고친다.
- **반대 방향(다른 컨텍스트에 알리기)은 미정이다.** 예를 들어 게임 분석이 끝나면 업적을 다시 판정해야 하는데, `game`은 `achievement`를 import할 수 없다. 둘 중 하나를 고른다(검토 포인트).
  - 이벤트: 이벤트 클래스를 `shared/event/`에 두고 `ApplicationEventPublisher`로 발행, 받는 쪽은 `@EventListener`
  - 스케줄러: 받는 쪽이 주기적으로 다시 판정 (`achievements_catalog.md`는 두 방법을 모두 열어 둠)

### 1-4. 영속성: jOOQ로 통일 (2026-12-09 결정)
- 읽기·쓰기 모두 jOOQ DSL로 SQL을 만들고 R2DBC `DatabaseClient`로 실행한다. Spring Data `CoroutineCrudRepository`와 `@Table` 엔티티는 만들지 않는다.
- 남은 예외는 `games`의 `R2dbcGameRepository` + `GameEntity`(`save`·`findById`·`existsBySourceGameId`·삭제)다. 이것도 jOOQ로 바꾼다.
- 이유
  - 쓰기 대부분이 UPSERT(`ON CONFLICT`), `INSERT … SELECT`, 컬럼 일부 수정이다. Spring Data R2DBC로는 `@Query`에 SQL 문자열을 쓰지 않고는 표현할 수 없고, 그러면 jOOQ의 컴파일 시점 검증을 잃는다.
  - R2DBC에는 JPA의 연관관계·변경 감지·cascade가 없다. 엔티티를 따로 둬도 얻는 게 적고, 테이블마다 Entity + `Persistable` 보일러플레이트만 는다.
  - 방식이 하나면 어댑터마다 다른 방식을 고르지 않는다.
- 명령·조회 분리(CQRS)가 필요해지면 라이브러리가 아니라 `port/out`을 명령용·조회용으로 나눠서 한다(선택).
- 세부 패턴(`bindQuery`, UPSERT, Snowflake ID)은 `.claude/rules/database.md`를 따른다.

### 1-5. 인터페이스(UseCase) · DTO 배치 기준
- **UseCase (`port/in`)**:
  - 단순 CRUD 리소스 → 리소스 단위 인터페이스 1개 (예: `ManageFolderUseCase`)
  - 복잡한 비즈니스 흐름/비동기 파이프라인 → 액션별 분리 (예: `RunGameAnalysisUseCase`, `ImportGameUseCase`)
  - 지금 `GetGameUseCase`가 이 기준과 어긋난다. 이름은 조회인데 삭제 3개(`deleteGame`·`deleteGames`·`deleteAllGames`)와 수정 2개(`updateAnnotations`·`updateNote`)가 들어 있다.
- **DTO (`adapter/in/web`)**:
  - 컨트롤러와 같은 `adapter/in/web/` 패키지에 두고, 영역별 `{영역}Response.kt` 한 파일에 Request·Response를 모은다. 지금 `GameResponse.kt`·`PuzzleResponse.kt`가 이렇게 되어 있고, 클래스가 몇 개 안 되는 폴더 DTO만 `FolderController.kt` 아래에 있다.
  - 변환 규칙: Domain → DTO는 `companion object { fun from(...) }`, DTO → Domain은 `fun toDomain()`.

---

## 2. 상수 & Enum 관리 규칙

> 핵심 목표: **도메인 분기는 `enum`과 `when` 완전성으로 안전하게** 처리한다. 상수는 **그 값을 쓰는 로직 옆에** 두고, **백엔드와 프론트가 같은 값을 따로 가진 곳은 목록으로 관리**해 한쪽만 바뀌지 않게 한다.

### 2-1. Backend (Kotlin)

**상수 위치: 그 값을 소유한 클래스 옆에 둔다.** `*Constants` 객체로 모으지 않는다.

| 상수 종류 | 둘 곳 | 실제 예 |
|---|---|---|
| 도메인 규칙의 임곗값 | 그 규칙을 가진 `object` | `MoveClassifier.BRILLIANT_WIN_TOLERANCE`, `PuzzleRules.MAX_PLAYER_MOVES` |
| 엔티티 제약 | 엔티티의 `companion object` | `Folder.MAX_NAME_LENGTH`, `GameNote.MAX_MEMO_LENGTH` |
| 한 클래스 안에서만 쓰는 값 | `private const val` | `MoveClassifier.MATE_SCORE`, `TimeControl.ONE_DAY_SECONDS` |
| HTTP 헤더 이름 등 웹 관련 값 | 어댑터 (`domain/`에 두면 헥사고날 위반) | `PuzzleController.VISITOR_HEADER` |

- 다른 클래스의 값이 필요하면 복사하지 말고 참조한다. 예: `PuzzleRules.MIN_UNIQUE_GAP = MoveClassifier.ONLY_MIN_WIN_GAP`
- 근거: 지금 백엔드 `const val` 19개는 8개 파일에 있고 모두 소유 클래스 옆에 있다. 백엔드 안에서 겹치는 상수는 없다. 한곳에 모으면 값이 쓰이는 로직과 떨어지기만 한다.

**백↔프론트 동기화 값: 실제로 겹치는 값은 여기 있다.** 한쪽을 바꾸면 다른 쪽도 같이 바꾼다.

| 값 | 백엔드 | 프론트 |
|---|---|---|
| 분석 depth 18 | `application.yml` `depth: ${CHESS_ENGINE_DEPTH:18}` | `features/game/constants.ts` `ANALYSIS_DEPTH` |
| 수 분류 값 (`brilliant`·`only`·`blunder`·`mistake`·`inaccuracy`) | `MoveClassifier`가 내는 문자열 | `features/game/types/game.ts` `MoveClassification` + `utils/moveSymbols.ts` 기호 + `components/MoveList.tsx` `CLASSIFICATION_BG` 색 + `utils/analysisStats.ts` 집계 |
| 퍼즐 테마 18종 | `PuzzleTheme` enum | `features/puzzle/types/puzzle.ts` 타입 + `utils/puzzleThemes.ts` 라벨·설명 |
| API로 나가는 enum | `GameSource`, `TimeCategory`, `RatingBand`, `OwnerOutcome`, `PuzzleOutcome`, `Color` | 같은 이름의 유니온 타입 (`OwnerOutcome`은 `GameOutcomeFilter`, `Color`는 `color: 'WHITE' \| 'BLACK'`) |

- **수 분류 판정은 백엔드(`MoveClassifier`)만 한다.** 프론트 `features/game/utils/classification.ts`에도 `MATE_SCORE`·`BRILLIANT_WIN_TOLERANCE`·`PIECE_VALUES`·분류 기준이 있지만, 자기 테스트 말고는 import하는 곳이 없는 옛 코드다(`docs/work-logs/analysis/fix_brilliant-legal-see_작업내역.md`). 판정 기준을 바꿀 때 이 파일은 맞추지 않는다. 지울지는 검토 포인트.

**타입 선택**

| 타입 | 주 용도 | 실제 예 |
|---|---|---|
| **`object`** | 상태 없는 도메인 규칙과 그 임곗값 | `MoveClassifier`, `PuzzleRules` |
| **`enum class`** | 고정된 선택지. DB 저장, API 응답, 유한한 도메인 분류. 항목마다 값이 필요하면 생성자 프로퍼티 | `GameSource`, `PuzzleTheme`, `TimeCategory`, `RatingBand(min, max)` |
| **`sealed interface`** | **기본 선택.** 하위 타입마다 데이터 모양이 다른 상태 모델링(ADT), 또는 한 타입이 여러 분류에 속할 때 | `AnalysisProgress` (지금 백엔드의 유일한 sealed 타입) |
| **`sealed class`** | 하위 타입이 공통 프로퍼티·생성자 초기화 로직을 공유해야 할 때만 | 지금은 없음 |

```kotlin
// ✅ 고정된 선택지: enum class (game/domain/GameSource.kt)
enum class GameSource {
    LICHESS, CHESS_COM, PGN
}

// ✅ 항목마다 값이 필요한 선택지: 생성자 프로퍼티 (game/domain/GameSearchCriteria.kt)
enum class RatingBand(val min: Int?, val max: Int?) {
    UNDER_1200(null, 1199),
    FROM_1200_TO_1499(1200, 1499),
    // …
    UNRATED(null, null),
}

// ✅ 하위 타입마다 데이터 모양이 다른 상태: sealed interface (game/domain/analysis/AnalysisProgress.kt)
sealed interface AnalysisProgress {
    data class Progress(val current: Int, val total: Int) : AnalysisProgress
    data class Completed(val analysis: GameAnalysisData) : AnalysisProgress
}
```

### 2-2. Frontend (TypeScript)
- TS `enum`은 쓰지 않고 **문자열 유니온 타입**을 쓴다. `tsconfig.app.json`의 `erasableSyntaxOnly: true` 때문에 `enum`은 이미 컴파일 오류라 ESLint 규칙은 따로 두지 않는다.
- 유니온마다 라벨·설정을 매기는 객체는 `Record<유니온, …>` 타입을 붙여 **항목이 빠지면 컴파일 오류**가 나게 한다. 리터럴 타입이 필요하면 `as const satisfies Record<…>`.
- 상수는 **관련 함수와 같은 파일**에 둔다. 한 컴포넌트만 쓰면 그 컴포넌트 파일에 둔다. feature 여러 곳에서 쓰는 설정값만 `features/{feature}/constants.ts`에 둔다.

```ts
// ✅ features/game/types/game.ts — 백엔드 enum과 1:1
export type GameSource = 'LICHESS' | 'CHESS_COM' | 'PGN'

// ✅ features/game/utils/timeCategory.ts — 관련 함수와 같은 파일, Record로 누락 방지
export const TIME_CATEGORY_LABELS: Record<TimeCategory, string> = {
  ULTRABULLET: '울트라불릿',
  BULLET: '불릿',
  // …
  OTHER: '기타',
}

// ✅ features/game/constants.ts — feature 여러 곳(GameViewer, useStockfish)에서 쓰는 설정값
export const ANALYSIS_DEPTH = 18
```

---

## 3. Frontend 폴더 구조 & 경계 규칙

현재 코드베이스의 Feature-Sliced 구조를 공식 표준으로 고정한다.

```text
frontend/src/
├── app/                       # 전역 Layout, Router, Providers
├── assets/                    # 이미지 등 정적 자원
├── shared/                    # 2개 이상 feature가 공유하는 코드만 배치
│   ├── api/                   # 공용 apiClient, visitorId
│   ├── components/            # 공용 UI (Dropdown, ConfirmDialog, LoadingSpinner 등)
│   ├── hooks/                 # 공용 훅 (useConfirm 등)
│   ├── types/                 # 공용 API 타입 (PagedResult 등)
│   └── constants.ts           # 전역 상수 (필요 시)
├── features/
│   └── {feature}/             # 예: game/, puzzle/, settings/
│       ├── index.ts           # 외부 공개 API (다른 feature는 여기만 import). settings/에는 아직 없음
│       ├── constants.ts       # feature 여러 곳에서 쓰는 설정값만 (필요할 때, 2-2)
│       ├── api/               # {feature}Api.ts, queries.ts, mutations.ts, queryKeys.ts
│       ├── components/        # 화면/도메인 컴포넌트 (+ __tests__/)
│       ├── hooks/             # 도메인 커스텀 훅 (+ __tests__/)
│       ├── stores/            # Zustand 스토어 (+ __tests__/)
│       ├── types/             # 도메인 TS 타입
│       └── utils/             # 순수 유틸 함수 (+ __tests__/)
└── test/                      # Vitest setup, test-utils, MSW mocks
```

### 경계 규칙
1. **Feature 간 직접 내부 import 금지**: `features/puzzle`이 `features/game`의 무언가가 필요하면 `features/game/index.ts`를 통하거나 `shared/`로 승격한다.
2. **`shared/` 승격 기준**: 2개 이상 feature에서 재사용될 때만 `shared/`로 이동 (단일 feature 전용이면 해당 feature 내부 유지).
3. **`api/` 표준 구성**: HTTP 호출(`*Api.ts`), 쿼리 키(`queryKeys.ts`), 조회 훅(`queries.ts`), 변경 훅(`mutations.ts`)으로 역할을 분리한다.

### 현재 위반과 정리 순서
규칙 1은 `frontend/CONVENTIONS.md`에 이미 있지만 지금 7곳이 어긴다. 규칙을 다시 적는 것만으로는 바뀌지 않으므로 코드를 먼저 정리하고 ESLint로 막는다.

| 가져다 쓰는 곳 | 가져오는 것 |
|---|---|
| `puzzle/components/PuzzleBoard.tsx` | `game/utils/moveHints` |
| `puzzle/components/PuzzleMoveList.tsx` | `game/utils/moveSymbols` |
| `puzzle/components/PuzzleSolver.tsx` | `game/utils/moveNumber`, `game/utils/timeCategory` |
| `puzzle/utils/puzzleFormat.ts` | `game/utils/moveNumber` |
| `puzzle/types/puzzle.ts` | `game/types/game` (`GameSource`, `PlayerResponse`, `TimeCategory`) |
| `game/components/GameViewer.tsx` | `settings/stores/settingsStore` |

1. game과 puzzle이 함께 쓰는 체스 유틸(`moveHints`, `moveSymbols`, `moveNumber`, `timeCategory`)은 규칙 2에 따라 `shared/`로 옮긴다.
2. 게임 타입은 `features/game/index.ts`에서 export하고, `settingsStore`는 `features/settings/index.ts`를 만들어 export한다.
3. 위반이 0이 되면 ESLint `no-restricted-imports`로 다른 feature의 내부 경로(`@/features/*/*`) import를 막는다.

---

## 4. 테스트 구조 규칙

### 4-1. Backend (Kotlin — Kotest + MockK + Testcontainers)
- **위치**: `src/test/kotlin/` 아래 `src/main/kotlin/`과 동일한 미러 경로 (`*Test.kt`).
- **스타일은 Spring을 띄우는지로 나눈다.**
  - Spring을 띄우지 않는 테스트: Kotest `DescribeSpec` (`describe` → `it`). 지금 `context`를 쓰는 파일은 없다.
  - `@SpringBootTest` 테스트: 새로 쓰는 것은 Kotest `DescribeSpec` + `@ApplyExtension(SpringExtension::class)` + 생성자 주입(`io.kotest:kotest-extensions-spring`, Kotest와 같은 버전). 2026-12-09에 `FolderPersistenceAdapterTest`를 옮겨 Spring Boot 4.0.5에서 통과를 확인했다. 나머지 8개(컨트롤러 4, 영속성 어댑터 3, `ChessriendApplicationTests`)는 아직 JUnit5 `@Test`다.
    - 처음에 JUnit5로 둔 이유("Spring 확장이 Kotest 6 미지원")는 5.x 시절 모듈 `io.kotest.extensions:kotest-extensions-spring:1.3.0` 기준이었다. Kotest 6부터 확장은 본체와 같은 `io.kotest` 그룹·버전으로 배포된다.
- **레이어별 테스트 전략**:

| 대상 레이어 | 테스트 유형 | 도구 | 실행 빈도 |
|---|---|---|---|
| `domain/` | 순수 단위 테스트 (Spring/DB 미기동) | `DescribeSpec` | 매 변경 (타깃 실행) |
| `application/` | 유스케이스 단위 테스트 | `DescribeSpec` + MockK (Port 모킹) | 매 변경 (타깃 실행) |
| `adapter/out/persistence/` | 통합 테스트 | `@SpringBootTest` + Testcontainers `PostgreSQLContainer("postgres:17")` + `@DynamicPropertySource` | 쿼리/스키마 변경 시 타깃 실행 |
| `adapter/in/web/` | 통합 테스트 (슬라이스 아님) | `@SpringBootTest(RANDOM_PORT)` + `@AutoConfigureWebTestClient` + Testcontainers. UseCase는 `@TestConfiguration`의 `@Primary` MockK 빈으로 바꾼다 | API 계약 변경 시 |
| `adapter/out/client/` | 외부 API 응답을 흉내 낸 단위 테스트 | `DescribeSpec` + MockWebServer | 클라이언트 변경 시 |
| `adapter/out/engine/` (실제 Stockfish) | 수동 | `RealEngineAnalysisTest`. `RUN_ENGINE_TEST` 환경변수와 실행 가능한 stockfish(`CHESS_ENGINE_PATH`)가 있을 때만 돈다 | 엔진·분류 로직 변경 시 |

- **필수 포함 케이스**: 정상 흐름 + **엣지 케이스**(경계값, 빈 목록, `null`, 커스텀 예외 발생).
- **타깃 실행**: 개발 중에는 전체 테스트 대신 `./gradlew test --tests "*{Domain}*"`로 변경 도메인만 빠르게 검증.

### 4-2. Frontend (React — Vitest + Testing Library + MSW)
- **위치**: 테스트 대상 폴더 바로 아래 `__tests__/{TargetName}.test.ts(x)` (현재 코드베이스 관례 유지).
- **대상별 전략**:
  - `utils/` · `stores/`: 순수 단위 테스트 (경계값·상태 전이·엣지 케이스 집중)
  - `api/` · `hooks/` · `components/`: Vitest + Testing Library + MSW(`src/test/mocks/`)
- **컴포넌트 테스트 필수 상태**
  - 데이터를 불러오는 컴포넌트: 정상 렌더링 + 로딩 + 에러 + 빈 상태(Empty) + 주요 사용자 인터랙션
  - 표시용 컴포넌트(`ChessKing` 등): 렌더링 + 주요 인터랙션만
- **실서버 계약 검증**: Mock 테스트가 잡지 못하는 BE↔FE 계약(실제 JSON, `null` 필드, DB 유지)은 워크플로우 Phase 4의 Playwright 단계에서 검증한다.
- 세부 작성법은 `frontend/TESTING.md`를 따른다.

---

## 5. `.claude/` 반영 매핑 (2026-12-09 반영)

규칙 파일과 문서는 아래대로 반영했다. ESLint `no-restricted-imports`, 훅, 아키텍처 테스트는 아직 적용하지 않았다(검토 포인트).

| 이 문서의 절 | 반영 위치 | 방식 |
|---|---|---|
| 1. Backend DDD/헥사고날 구조 | 1-2·1-3·1-5 → `.claude/rules/architecture.md` (신규, 패키지 트리는 `CLAUDE.md`와 겹치니 빼기) / 1-4 → `.claude/rules/database.md` 갱신 | Rules (+ 컨텍스트 간 import 금지는 훅 또는 아키텍처 테스트로 강제 검토) |
| 2. 상수 & Enum 관리 | 2-1 상수 위치·타입 선택 → `.claude/rules/kotlin.md` 보강 / 백↔프론트 동기화 표 → `.claude/rules/be-fe-sync.md` (신규) / 2-2 → `.claude/rules/react.md` 보강 | Rules. TS `enum` 금지는 `erasableSyntaxOnly`가 이미 막으므로 ESLint 규칙 불필요 |
| 3. Frontend 폴더 구조 & 경계 | `frontend/CONVENTIONS.md`의 구조 절을 이 트리로 교체. 지금 문서에는 없는 `analysis/`·`review/`·`App.tsx`·`shared/utils`가 적혀 있고, 테스트 위치가 실제 `__tests__/`가 아니라 "소스 옆"으로 되어 있다 (`react.md`는 이미 `CONVENTIONS.md`를 가리킴) | 문서 + import 7곳 정리 후 ESLint `no-restricted-imports` |
| 4. 테스트 구조 | `.claude/rules/testing.md` (신규) | Rules (+ 필요 시 "`@SpringBootTest`가 없는 파일의 `@Test`" 경고 훅, 맥·Windows 두 판) |

---

## 검토 포인트 (수정·확정용)
- [x] `game/` 안의 `puzzle`·`analysis`는 빼지 않는다. 새 컨텍스트부터 최상위로 둔다 (1-1, 1-2)
- [x] 컨텍스트 간 참조: 자기 `port/out` + jOOQ로 상대 테이블을 읽기만 하고, 다른 컨텍스트 코드는 import 금지 (1-3)
- [x] 영속성: jOOQ로 통일하고 `games`도 전환 (1-4)
- [ ] 다른 컨텍스트에 알리는 방법: `shared/event/` 이벤트 vs 스케줄러 (1-3)
- [ ] 다른 컨텍스트 테이블에 FK를 걸지 (예: `game_tags.game_id → games.id`). 건다면 게임 삭제가 막히지 않게 `ON DELETE CASCADE`로 할지
- [ ] 컨텍스트 간 import 금지를 훅(맥·Windows 두 판)으로 막을지, 아키텍처 테스트로 막을지
- [x] `object *Constants`로 모으지 않는다. 상수는 소유 클래스 옆에 두고, 백↔프론트 동기화 값만 표로 관리한다 (2-1)
- [x] JUnit `@Test`는 새 파일과 `@SpringBootTest`가 없는 파일에서만 막는다(`test-style-guard` 훅). Spring을 띄우지 않는 테스트는 `DescribeSpec`, 새로 쓰는 `@SpringBootTest`도 `DescribeSpec` + Spring 확장 (4-1, 2026-12-09 갱신)
- [ ] 남은 JUnit5 `@SpringBootTest` 8개를 Kotest로 옮길지. 다 옮기면 훅의 `@SpringBootTest` 예외를 없앤다. 컨트롤러 테스트(WebTestClient + `@Primary` MockK 빈)는 확장으로 아직 돌려 보지 않았다
- [x] feature 간 내부 경로 import는 ESLint로 막는다. 단, 위반 7곳을 먼저 정리한 뒤 (3)
- [ ] 프론트 `utils/classification.ts`(호출하는 곳이 없는 옛 분류 코드)를 지울지 (2-1)
