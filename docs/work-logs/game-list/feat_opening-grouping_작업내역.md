# feat/opening-grouping 작업내역

게임 목록 왼쪽 메뉴의 "오프닝별"을 **패밀리 → 변화 2단계**로 묶는다.
(예: Italian Game > Two Knights Defense / Giuoco Pianissimo / Evans Gambit)

## 결정 사항
- **오프닝 이름은 리체스 공개 오프닝 표로 다시 판정한다** — 플랫폼이 준 이름을 쓰지 않는다
  - 표: [lichess-org/chess-openings](https://github.com/lichess-org/chess-openings) `a~e.tsv` (eco·name·pgn, 3,865줄). 라이선스 CC0 1.0 (README: "As a collection of facts, this data set is in the public domain")
  - 이유: chess.com 이름은 URL 슬러그를 풀어 쓴 것이라 구분자가 없고("Giuoco Piano Game Giuoco Pianissimo Variation 4...Nf6"), 체계도 리체스와 다르다(Giuoco Piano 와 Italian 이 다른 패밀리, "Two Knights" vs "Two Knights Defense"). 플랫폼 이름을 잘라 쓰는 안은 사용자와 논의해 기각
  - 판정 방식은 리체스와 같다: 수순을 재생해 표에 있는 포지션 중 **가장 깊은 것**의 이름. 포지션으로 비교하므로 수순이 바뀌어도(트랜스포지션) 같은 이름
- **묶는 기준은 이름, ECO 가 아니다** — 같은 이름이 여러 ECO 에 걸친다(Evans Gambit C51/C52, Two Knights C55/C58)
  - 1단계 = 이름의 콜론 앞(패밀리), 2단계 = 콜론 뒤 첫 쉼표까지(변화). 하위 변화는 변화에 합친다
  - 변화 이름 없이 패밀리 이름만 붙은 게임 = **기본형** (변화 목록 맨 끝)
- 이미 저장된 게임은 **서버 시작 때 백그라운드로 재판정**한다(`chess.opening.reclassify-on-startup`, 기본 true). 판정이 달라진 게임만 고친다
  - 원래 플랫폼 이름은 저장된 PGN 태그(chess.com `ECOUrl`, 리체스 `Opening`)에 남아 있다
- 내 DB 121게임으로 미리 돌려 본 결과: 이름 95종 → 패밀리 41개. Italian Game 13게임(Two Knights Defense 7 · Giuoco Pianissimo 4 · Anti-Fried Liver Defense 1 · Evans Gambit 1)

## 계약

| 엔드포인트 | 요청 | 응답 (null 허용) | 에러 |
|---|---|---|---|
| `GET /api/games/openings` (응답 모양 변경) | 없음 | `[{ family, count, variations: [{ variation?, count }] }]` — 패밀리·변화 모두 게임 많은 순, 같으면 이름 순. `variation: null` = 기본형, 맨 끝 | — |
| `GET /api/games` (오프닝 파라미터 변경) | `openingFamily?`, `openingVariation?`, `openingBase?`(기본 false). 옛 `opening` 은 없앰 | 그대로 | 400: 패밀리 없이 변화/기본형만, 또는 변화+기본형 함께 |

- 거르는 규칙 (`opening_name` 기준)
  - 패밀리: `= 'Italian Game'` 또는 `LIKE 'Italian Game:%'`
  - 변화: `= 'Italian Game: Two Knights Defense'` 또는 `LIKE 'Italian Game: Two Knights Defense,%'`
  - 기본형: `= 'Italian Game'`
- DB: 스키마 변경 없음. `opening_eco`·`opening_name` 값만 표 판정 결과로 바뀐다(chess.com 게임도 ECO 가 채워진다)
- BE↔FE 값 계약: 새 enum 없음

## 1. 백엔드

### What
- 표 데이터 `resources/openings/{a..e}.tsv` (리체스 저장소 커밋 `48a8c0e`, 2026-11-20)
- **포트** `port/out/OpeningBook` — `lookup(fen): Opening?`
- **어댑터** `adapter/out/chess/LichessOpeningBook`
  - 표의 각 라인을 chesslib 으로 재생해 "끝 포지션 → 오프닝" 맵을 만든다(처음 조회 때 한 번, 3,864 포지션 / 같은 포지션 중복 1)
  - 포지션 키 = FEN 앞 세 칸(기물 배치·차례·캐슬링). 앙파상 칸·수 카운터는 FEN 출처마다 표기가 달라 뺐다
- **application** `OpeningClassifier` — SAN 을 재생해 가장 깊게 맞는 포지션의 이름. 하나도 안 맞으면(수 없음·비표준 시작·잘못된 SAN) 원래 오프닝 유지
  - 가져온 게임은 수마다 FEN 이 비어 있어(클라이언트가 채우지 않음) 저장된 FEN 대신 SAN 을 재생한다
  - 적용: `ImportGameService`(가져오기), `CreateGameFromPgnService`(PGN 붙여넣기, `[Opening]` 태그보다 우선)
- **application** `OpeningReclassificationWorker` — 서버 시작 때 전체 게임을 200개씩 훑어 재판정, 바뀐 것만 `GameRepository.updateOpening`
- **도메인**
  - `Opening.family` / `variation`
  - `OpeningGroup.kt`: `OpeningCount`(GameSearchCriteria.kt 에서 옮김), `OpeningFamilyCount.groupOf`, `OpeningVariationCount`, `OpeningFilter`(sealed: `Family`/`Variation`/`Base`, `of(family, variation, base)` 검증)
  - `GameSearchCriteria.opening`: `String?` → `OpeningFilter?`
- **영속성** `GamePersistenceAdapter`
  - `openingCondition` — 위 계약의 거르는 규칙
  - LIKE 는 PostgreSQL 기본 이스케이프(백슬래시)로 직접 이스케이프한다. jOOQ `startsWith`·`like(value, escape)` 는 이스케이프용 리터럴을 인라인 파라미터로 만들어 `query.params` 에 섞이고, `bindQuery` 의 순번 바인딩과 개수가 어긋났다(`Binding index 4 when only 4 parameters are expected`)
  - `updateOpening(id, opening)` 추가
  - `findAll` 정렬에 `id desc` 보조 정렬 — 같은 시각 게임이 페이지를 넘길 때 빠지거나 겹치지 않게(재판정 워커가 페이지로 훑음)
- **웹** `GET /api/games/openings` 응답 `OpeningFamilyResponse`/`OpeningVariationResponse`, `GET /api/games` 의 `openingFamily`·`openingVariation`·`openingBase`
- `GetGameUseCase.getOpeningCounts` → `getOpeningGroups`

### 리체스 이름 체계에서 알아 둘 것
- 패밀리가 갈라지는 이름이 있다: `London System`(패밀리) vs `Queen's Pawn Game: London System`, `King's Gambit Accepted` vs `King's Gambit`, `Englund Gambit Declined` vs `Englund Gambit`. 표의 이름을 그대로 따른다
- 같은 계열이 다른 변화로 갈 수 있다: `Italian Game: Giuoco Pianissimo`(C50, 4.d3) vs `Italian Game: Classical Variation, Giuoco Pianissimo`(C54, 4.c3 … d3)

### Key files
- `game/port/out/OpeningBook.kt`, `game/adapter/out/chess/LichessOpeningBook.kt`, `src/main/resources/openings/*.tsv` (신규)
- `game/application/OpeningClassifier.kt`, `OpeningReclassificationWorker.kt` (신규), `ImportGameService.kt`, `CreateGameFromPgnService.kt`, `GetGameService.kt`
- `game/domain/Opening.kt`, `OpeningGroup.kt`(신규), `GameSearchCriteria.kt`
- `GameRepository.kt`, `GamePersistenceAdapter.kt`, `GetGameUseCase.kt`, `GameController.kt`, `GameResponse.kt`
- `src/test/resources/application-test.yml` — 테스트에서는 시작 시 재판정 끔
- 테스트 (신규는 모두 Kotest `DescribeSpec`)
  - `OpeningTest`(4), `OpeningGroupTest`(9), `LichessOpeningBookTest`(6, 실제 표), `OpeningClassifierTest`(6, 실제 표 + chesslib), `OpeningReclassificationWorkerTest`(3)
  - `GamePersistenceAdapterTest.Openings`: 패밀리·변화·기본형 거르기 / LIKE 와일드카드 / `updateOpening`
  - `GameControllerTest`: 묶음 응답, 변화·기본형 거르기, 400
  - `ImportGameServiceTest`(+1), `CreateGameFromPgnServiceTest`(+1), `GetGameServiceTest`(묶음)

## 2. 프론트

시안 `docs/mockups/opening-grouping-ui.html`의 두 안(A 왼쪽 메뉴 트리 / B 패밀리 + 변화 칩) 중 **A**로 정했다. 변화 이름 없는 묶음의 화면 이름은 **기본형**.

> 표기(2026-12-12 결정): 사용자가 읽는 글과 화면(버튼 이름 「Italian Game 바리에이션 펼치기」 등)에서는 오프닝 안의 갈래를 **바리에이션**, 첫 단계를 **오프닝**이라 부른다(`GLOSSARY.md` 4번 표). "변형"은 분석의 변형선과 헷갈려 쓰지 않는다. 아래 기록과 백엔드 주석의 "패밀리·변화"는 코드 이름(`family`·`variation`)을 옮긴 개발용 말이다.

### What
- **타입** `types/game.ts`
  - `OpeningCount { name, count }` → `OpeningFamily { family, count, variations }` + `OpeningVariation { variation: string | null, count }`
  - `GameFilter.opening` → `openingFamily` · `openingVariation` · `openingBase`
- **API** `fetchOpeningCounts` → `fetchOpeningGroups`(같은 `/api/games/openings`), `fetchGames`는 `openingBase`가 true일 때만 보낸다(백엔드 기본값 false). 훅 `useOpeningCounts` → `useOpeningGroups`(쿼리 키 `gameKeys.openings()` 그대로)
- **선택 상태** `utils/gameFilters.ts`
  - `LnbSelection`의 오프닝: `{ type: 'opening', family, variation? }` — `variation` 없음 = 패밀리 전체, 문자열 = 그 변화, `null` = 기본형(백엔드 응답의 `variation: null`과 같은 뜻)
  - `openingFilterOf(selection)` → 목록 조회 파라미터, `selectionTitleParts(selection)` → 제목 조각, `OPENING_BASE_LABEL = '기본형'`
- **`GameLnb`** — "오프닝별"을 패밀리 → 변화 트리로
  - `OpeningFamilyItem`: 패밀리 한 줄 + 펼친 변화 목록
    - 패밀리 이름을 누르면 패밀리 전체를 고르고 변화도 펼친다. `›` 버튼은 펼치기·접기만 한다(`aria-expanded`, 라벨 "`{패밀리}` 변화 펼치기/접기")
    - 이름 붙은 변화가 없는 패밀리(기본형만, 예: Modern Defense)는 `›` 대신 같은 너비 빈자리 — 패밀리 이름 줄이 어긋나지 않게
    - 변화 목록은 왼쪽 세로선(`border-l border-amber-200`, 다크 `gray-600`) + 작은 글자(`text-[13px]`), `role="group"`·`aria-label="{패밀리} 변화"`
    - 기본형은 맨 끝, 흐린 글자(`muted`)
  - 펼친 패밀리는 `Set<string>` 상태. 처음부터 오프닝을 고른 상태로 열리면 그 패밀리를 펼쳐 둔다
  - `LnbItem`에 `shape`(`item`/`family`/`variation`)·`muted`·`title`(긴 이름은 잘리고 마우스를 올리면 전체) 추가. 오프닝 앞 회색 네모 아이콘은 `›`와 겹쳐 뺐다(폴더 아이콘은 그대로)
  - 패밀리 8개 + 더보기는 그대로(변화 수는 세지 않음)
- **`GameListPage`** — `openingFilterOf`로 조회, 제목은 "Italian Game › Two Knights Defense"(구분자 `›`는 `text-amber-400`, 읽기 도구에는 숨김)

### 사용법
```tsx
// 패밀리 전체
onSelect({ type: 'opening', family: 'Italian Game' })
// 변화 (하위 변화 포함 — "Two Knights Defense, Modern Bishop's Opening"도 들어간다)
onSelect({ type: 'opening', family: 'Italian Game', variation: 'Two Knights Defense' })
// 기본형
onSelect({ type: 'opening', family: 'Sicilian Defense', variation: null })

openingFilterOf({ type: 'opening', family: 'Sicilian Defense', variation: null })
// → { openingFamily: 'Sicilian Defense', openingBase: true }
```

### Key files
- `features/game/types/game.ts`, `api/gameApi.ts`, `api/queries.ts`, `utils/gameFilters.ts`
- `features/game/components/GameLnb.tsx`, `GameListPage.tsx`
- 테스트
  - `utils/__tests__/gameFilters.test.ts`(신규): `openingFilterOf` 4 · `selectionTitleParts` 2
  - `GameLnb.test.tsx`: 패밀리 8개 + 더보기, 패밀리 누르면 고르고 펼침(기본형 맨 끝), `›`는 펼치기·접기만, 변화·기본형 선택, 기본형만 있는 패밀리는 `›` 없음, 변화를 고른 채 열리면 펼쳐져 있음
  - `GameListPage.test.tsx`: 패밀리·변화·기본형 조회 파라미터와 제목
  - `gameApi.test.ts`: 오프닝 쿼리스트링(`openingBase=false`는 안 보냄)

## 3. 검증
| 단계 | 돌린 것 | 결과 |
|---|---|---|
| 백엔드 테스트 | `./gradlew test` | 434 통과, 1 건너뜀(실엔진) |
| 프론트 테스트 | `pnpm vitest run` | 42 파일 392 통과 |
| 린트·빌드 | `pnpm lint`, `pnpm build` | 통과 |
| 실서버 API | 새 코드 백엔드(:8082) `curl` | 패밀리 41개 121게임, 패밀리·변화·기본형 거르기 13/7/2게임, 패밀리 없는 변화·변화+기본형 400 |
| 실서버 화면 | Playwright(:5174 → :8082) | 패밀리 선택 → 펼침·제목, Sicilian Defense 펼치기 → 기본형 선택 → "Sicilian Defense › 기본형" 2게임, 콘솔 에러 0, API 전부 200 |

- 서버 시작 재판정 로그: `opening book loaded: lines=3865 positions=3864 duplicates=1`, `opening reclassification done: scanned=121 changed=120` (개발 DB 기존 이름은 작업 전 따로 백업)

## 4. 문서
- `src/main/resources/openings/README.md`(신규) — 표 출처·커밋·CC0, 형식, 표를 새로 받는 순서
- `NOTICE`, `frontend/public/THIRD_PARTY_NOTICES.txt` — 리체스 오프닝 표(CC0) 고지. CC0라 의무는 아니지만 출처를 남김
- `src/README.md`(구조도·API 표), 패키지 README(`domain`·`application`·`port`·`adapter`), `CLAUDE.md` 구조도, `frontend/README.md`, `docs/guide.md`(오프닝별 사용법)
- 패치 노트 `docs/patch-notes/2026-12-12_opening-grouping.md`
- 용어집 `GLOSSARY.md`: 1번 표 오프닝별에 바리에이션·기본형, 4번 표에 "패밀리 → 오프닝", "변화·변형 → 바리에이션" 두 줄
- 가이드 사진 `docs/images/guide/03-game-list.png` 다시 찍음 (Sicilian Defense를 펼친 모습, 1280×1047)
  - 예전 사진처럼 **가상 데모 데이터**(alice·bob 등)로 찍었다. 브라우저에서 `/api/games`·`/api/games/openings`·`/api/folders` 응답만 가로채 바꾸고 나머지 `/api` 요청은 막아, 실제 게임·상대 닉네임이 섞이지 않고 DB도 바뀌지 않는다
