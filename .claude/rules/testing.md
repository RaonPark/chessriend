---
paths:
  - "src/test/**/*.kt"
  - "frontend/**/*.test.ts"
  - "frontend/**/*.test.tsx"
---

# Testing

> 근거: `docs/code-structure-rules.md` 4절

## Backend (Kotest + MockK + Testcontainers)

- 위치: `src/test/kotlin/` 아래 `src/main/kotlin/`과 같은 경로, `*Test.kt`
- **스타일**
  - Spring을 띄우지 않는 테스트 → Kotest `DescribeSpec` (`describe` → `it`)
  - `@SpringBootTest` 테스트 → 새로 쓰는 것은 Kotest `DescribeSpec` + `@ApplyExtension(SpringExtension::class)` + 생성자 주입 (`FolderPersistenceAdapterTest`)
    - 확장 모듈: `io.kotest:kotest-extensions-spring`, Kotest 본체와 같은 버전. 5.x 시절의 `io.kotest.extensions:kotest-extensions-spring:1.3.x`가 아니다
    - 2026-12-09 Spring Boot 4.0.5(Spring 7.0.6) + Kotest 6.1.4에서 영속성 테스트 통과를 확인했다. 컨트롤러 테스트(WebTestClient + `@Primary` MockK 빈)도 2026-12-12 이 방식으로 통과했다(`PatchNoteControllerTest`)
  - 나머지 `@SpringBootTest` 8개는 아직 JUnit5 `@Test` + `runTest`다. 이 8개를 고치는 것은 허용한다
  - `test-style-guard` 훅이 JUnit `@Test`를 막는다: 새로 만드는 테스트 파일, `@SpringBootTest`가 없는 테스트 파일. 8개를 다 옮기면 `@SpringBootTest` 예외를 없앤다

| 대상 | 방식 | 참고 파일 |
|---|---|---|
| `domain/` | `DescribeSpec`, Spring·DB 없이 | `MoveClassifierTest` 등 |
| `application/` | `DescribeSpec` + MockK로 `port/out` 모킹 (`coEvery`/`coVerify`) | `FolderServiceTest` |
| `adapter/out/persistence/` | `@SpringBootTest` + `@ActiveProfiles("test")` + `PostgreSQLContainer("postgres:17")` + `@DynamicPropertySource` | `FolderPersistenceAdapterTest` |
| `adapter/in/web/` | `@SpringBootTest(RANDOM_PORT)` + `@AutoConfigureWebTestClient` + Testcontainers. UseCase는 `@TestConfiguration`의 `@Primary` MockK 빈으로 바꾼다 (슬라이스 테스트 아님) | `PatchNoteControllerTest`(DescribeSpec), `GameControllerTest`(JUnit) |
| 로그인이 필요한 API의 컨트롤러 테스트 | 위와 같고 `@Import(LoggedInWebTestClientConfig::class)`를 더한다(로그인 쿠키·CSRF를 붙인다). 빠지면 모두 401. 접근 규칙 자체는 `SecurityConfigTest`에서만 본다 | `FolderControllerTest` |
| `adapter/out/client/` | `DescribeSpec` + MockWebServer로 외부 API 응답 흉내 | `LichessClientTest`, `ChessComClientTest` |
| 실제 Stockfish | `RealEngineAnalysisTest` — `RUN_ENGINE_TEST` 환경변수와 실행 가능한 stockfish(`CHESS_ENGINE_PATH`)가 있을 때만 돈다 | |

- 영속성 테스트는 컨테이너 DB를 테스트끼리 공유한다. 테스트마다 고유 값(`UUID` 태그 등)을 써서 서로의 데이터에 영향받지 않게 한다
- 필수 케이스: 정상 흐름 + 엣지 케이스(경계값, 빈 목록, `null`, 커스텀 예외 발생)
- 개발 중에는 전체 대신 타깃 실행: `./gradlew test --tests "org.raonpark.chessriend.game.application.FolderServiceTest"`
  - **클래스 전체 이름으로 준다.** Kotest 스펙은 와일드카드(`*FolderService*`)를 주면 거르지 않고 전부 돈다(Kotest 6.1.4에서 확인). JUnit 테스트는 와일드카드로도 걸러진다

```kotlin
// ✅ 단위 테스트: DescribeSpec + MockK
class FolderServiceTest : DescribeSpec({
    val repository = mockk<FolderRepository>(relaxUnitFun = true)
    val service = FolderService(repository)

    beforeEach { clearMocks(repository) }

    describe("createFolder") {
        it("같은 이름의 폴더가 있으면 DuplicateFolderNameException") {
            coEvery { repository.existsByName("블리츠", null) } returns true
            shouldThrow<DuplicateFolderNameException> { service.createFolder("블리츠", emptyList()) }
        }
    }
})

// ✅ Spring 통합 테스트: DescribeSpec + SpringExtension + 생성자 주입
@SpringBootTest
@ActiveProfiles("test")
@ApplyExtension(SpringExtension::class)
class FolderPersistenceAdapterTest(
    folders: FolderPersistenceAdapter,
    games: GamePersistenceAdapter,
) : DescribeSpec({
    val tag = UUID.randomUUID().toString().take(6)  // 컨테이너 DB를 공유하므로 고유 값

    describe("폴더 만들기") {
        it("폴더를 만들고 ID로 조회한다") { /* … suspend 함수를 그대로 호출, runTest 불필요 */ }
    }
}) {
    companion object {
        val postgres = PostgreSQLContainer("postgres:17").apply { start() }

        @DynamicPropertySource
        @JvmStatic
        fun configureProperties(registry: DynamicPropertyRegistry) { /* r2dbc·datasource·flyway URL */ }
    }
}
```

## Frontend (Vitest + Testing Library + MSW)

- 위치: 대상 폴더 아래 `__tests__/{Target}.test.ts(x)`
- `utils/`·`stores/` → 순수 단위 테스트(경계값·상태 전이·엣지 케이스)
- `api/`·`hooks/`·`components/` → Testing Library + MSW(`src/test/mocks/`)
- 컴포넌트 테스트에서 다룰 상태
  - 데이터를 불러오는 컴포넌트: 정상 + 로딩 + 에러 + 빈 상태 + 주요 인터랙션
  - 표시용 컴포넌트(`ChessKing` 등): 렌더링 + 주요 인터랙션
- 작성 패턴(`renderWithProviders`, MSW 핸들러, fixture, `userEvent`, `renderHook`)은 `frontend/TESTING.md`를 따른다
