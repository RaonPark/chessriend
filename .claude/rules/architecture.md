---
paths:
  - "src/main/kotlin/**/*.kt"
---

# 바운디드 컨텍스트 · UseCase · DTO

> 근거와 예시: `docs/code-structure-rules.md` 1절. `game/` 패키지 트리는 `CLAUDE.md`.

## 새 기능을 둘 곳

- 자기 테이블과 자기 화면이 있고, `game`이 이 기능을 몰라도 동작한다 → **최상위 컨텍스트** (`achievement/`, `user/`, `collection/` — `docs/achievements_catalog.md` Part D)
  - 사례: `user/`(2026-12-26, 사용자·로그인·접근 규칙), `patchnote/`(2026-12-12). 테이블 대신 `adapter/out/markdown/`이 classpath 마크다운을 읽는다
- 게임 데이터의 한 측면이다(게임 없이는 의미가 없고 게임 로직과 직접 맞물린다) → **`game/` 안**, `game/domain/` 하위 패키지 (`analysis`, `puzzle`)
- 어느 쪽인지 애매하면 정하기 전에 묻는다
- 새 컨텍스트는 `domain/`·`port/in`·`port/out`·`application/`·`adapter/`를 자기 패키지 안에 통째로 둔다. 기존 `game/`은 옮기지 않는다

## 컨텍스트 간 참조

- **다른 컨텍스트의 코드는 import하지 않는다.** `domain/`·`port/`·`application/`·`adapter/` 모두 해당한다
  - 여러 컨텍스트가 함께 의존할 수 있는 것: `shared/`, jOOQ 생성 코드(`org.raonpark.chessriend.jooq`)
  - Why: 코드로 엮이면 한 컨텍스트의 도메인 변경이 다른 컨텍스트로 번진다
- 다른 컨텍스트의 데이터가 필요하면
  1. 자기 `port/out`에 필요한 만큼만 조회 인터페이스를 둔다
  2. 자기 `adapter/out/persistence/`가 그 테이블을 jOOQ로 읽고, **자기 `domain/` 모델**로 바꿔 돌려준다
- 다른 컨텍스트의 테이블은 **읽기만** 한다. INSERT·UPDATE·DELETE는 그 테이블을 소유한 컨텍스트만
- 두 컨텍스트가 같은 값 객체·enum을 써야 하면 복사하지 말고 `shared/domain/`으로 옮긴다
- `shared/`는 어떤 컨텍스트도 import하지 않는다
- 다른 컨텍스트가 읽는 테이블의 스키마를 바꾸면, jOOQ 재생성 뒤 컴파일 오류가 나는 다른 컨텍스트 어댑터도 같은 작업에서 고친다
- **아직 안 정한 것 — 구현 전에 묻는다**
  - 다른 컨텍스트에 알리는 방법(예: 게임 분석 완료 → 업적 재판정): `shared/event/` 이벤트 vs 받는 쪽 스케줄러
  - 다른 컨텍스트 테이블에 FK를 걸지, 건다면 `ON DELETE CASCADE`로 할지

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
// GAMES를 SELECT만 하고, 결과는 achievement/domain 타입으로 돌려준다
```

## UseCase (`port/in`)

- 단순 CRUD 리소스 → 리소스 단위 인터페이스 1개 (`ManageFolderUseCase`)
- 복잡한 흐름·비동기 파이프라인 → 액션별로 나눈다 (`RunGameAnalysisUseCase`, `ImportGameUseCase`, `RecordPuzzleAttemptUseCase`)
- `GetGameUseCase`는 이 기준과 어긋난다(조회 이름인데 삭제 3개·수정 2개). 여기에 쓰기 메서드를 더 늘리지 않는다

## DTO (`adapter/in/web`)

- 컨트롤러와 같은 패키지의 `{영역}Response.kt` 한 파일에 Request·Response를 모은다 (`GameResponse.kt`, `PuzzleResponse.kt`)
- 변환: Domain → DTO는 `companion object { fun from(...) }`, DTO → Domain은 `fun toDomain()`
