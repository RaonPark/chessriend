---
paths:
  - "**/persistence/**/*.kt"
  - "**/out/**/*.kt"
---

# R2DBC + jOOQ

## Query Strategy

- **읽기·쓰기 모두 jOOQ DSL + R2DBC `DatabaseClient`** 로 실행한다 (2026-12-09 결정, `docs/code-structure-rules.md` 1-4)
  - Why: 스키마 변경을 컴파일 타임에 잡기 위함(raw SQL은 런타임에야 터짐). 쓰기 대부분이 UPSERT·`INSERT … SELECT`·컬럼 일부 수정이라 Spring Data로는 `@Query` 문자열 없이 표현할 수 없다. R2DBC에는 JPA의 연관관계·변경 감지가 없어 엔티티를 따로 둘 이점도 적다
- Spring Data `CoroutineCrudRepository`와 `@Table` 엔티티는 만들지 않는다
  - 남은 예외: `games`의 `R2dbcGameRepository` + `GameEntity`(저장·단건 조회·`existsBySourceGameId`·삭제). jOOQ로 바꿀 예정이니 여기에 Repository 메서드를 더 늘리지 않는다
- 다른 컨텍스트의 테이블은 읽기만 한다 (`architecture.md`)
- Code generation: `./gradlew generateJooq` after Flyway migration (`generateJooq` mustRunAfter `flywayMigrate`, jOOQ 3.19)
  - Generated package: `org.raonpark.chessriend.jooq` / path: `build/generated-src/jooq/main/` (gitignored)
  - 테이블 참조 import 예: `org.raonpark.chessriend.jooq.tables.references.GAMES`
- ID: Snowflake — INSERT 전에 `snowflakeIdGenerator.nextId()`로 만든다(DB 시퀀스 없음). 남아 있는 Spring Data 엔티티(`GameEntity`)는 `Persistable<Long>` + `isNewEntity`로 INSERT/UPDATE를 구분한다(jOOQ로 바꾸면 필요 없음)
- 동시 갱신: `@Version` 대신 단일 쿼리 원자 처리 — `insertInto(...).onConflict(KEY).doUpdate()`(UPSERT), `onConflictDoNothing()`(중복 무시). 여러 쓰기를 한 단위로 묶을 때만 `@Transactional`

## jOOQ DSL → R2DBC Execution Pattern

동적 조건은 `DSL.trueCondition()`으로 시작해 `?.let { }`로 덧붙인다(조건 0개여도 valid). 실행은 `query.params`를 순회 바인딩하며, **jOOQ `JSONB`는 R2DBC가 직접 인코딩 못 하므로 `Json.of(...)`로 변환**하고, **null 값은 `bindNull(index, type)`**으로 바인딩한다. (WHERE의 null 비교는 `= NULL`이 아니라 `isNull()`)

```kotlin
// ✅ jOOQ DSL로 타입 세이프 쿼리 작성 (동적 WHERE)
var query = dsl.select(DSL.asterisk())
    .from(GAMES)
    .where(DSL.trueCondition())
source?.let { query = query.and(GAMES.SOURCE.eq(it.name)) }
timeCategory?.let { query = query.and(GAMES.TIME_CATEGORY.eq(it.name)) }
val finalQuery = query.orderBy(GAMES.PLAYED_AT.desc()).limit(limit).offset(offset)

// ✅ jOOQ → SQL string → DatabaseClient 실행 (params 순회 + JSONB 변환)
fun bindQuery(query: org.jooq.Query): DatabaseClient.GenericExecuteSpec {
    var spec = databaseClient.sql(query.getSQL(ParamType.NAMED))
    query.params.entries.forEachIndexed { index, (_, param) ->
        spec = when (val v = param.value) {
            null -> spec.bindNull(index, param.type)   // 값 지우기(SET col = NULL) 등
            is JSONB -> spec.bind(index, Json.of(v.data()))   // jOOQ JSONB → R2DBC Json
            else -> spec.bind(index, v)
        }
    }
    return spec
}
bindQuery(finalQuery).map { row, _ -> toEntity(row) }.all().asFlow()

// ❌ raw SQL 문자열 직접 작성 금지
databaseClient.sql("SELECT * FROM games WHERE source = :source")
```

> 실제 구현: `bindQuery`는 어댑터마다 `private fun`으로 들어 있다(`GamePersistenceAdapter`·`GameAnalysisPersistenceAdapter`·`FolderPersistenceAdapter`·`PuzzlePersistenceAdapter`·`PositionEvalCachePersistenceAdapter`). 새 어댑터도 같은 형태를 따르고, 바인딩 규칙(JSONB·null)을 바꾸면 모두 함께 고친다.

## JSONB

- 도메인 ↔ JSONB: Jackson(`tools.jackson`)으로 직렬화 후 `org.jooq.JSONB.jsonb(string)`(쓰기) / 컬럼 조회는 `io.r2dbc.postgresql.codec.Json`(`row.get("col", Json::class.java)`)
- jOOQ DSL로 짠 쿼리를 R2DBC로 실행할 때 jOOQ `JSONB` 파라미터는 `Json.of(jsonb.data())`로 변환해 바인딩(위 `bindQuery` 참고)
