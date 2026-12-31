# feat/patch-notes 작업내역

> 이후 변경: 상단 메뉴의 **N** 표시와 「버전 읽는 법」은 2026-12-31에 없앴다. [update_patch-notes-menu_작업내역.md](update_patch-notes-menu_작업내역.md)

패치 노트를 앱 안에서 버전별로 볼 수 있는 화면(상단 메뉴 **패치 노트**)을 만든다.
버전은 게임처럼 `대규모 업데이트.업데이트.패치`(예: `1.2.1`)로 붙인다.

시안: `docs/mockups/patch-notes-ui.html` (A안 확정)

## What

- 상단 메뉴 **패치 노트**(`/patch-notes`) — 왼쪽 버전 목록 + 오른쪽 글. 새 글이 있으면 메뉴 옆에 **N**, 꼬리말에 현재 버전 링크
- 백엔드 새 컨텍스트 `patchnote/` — `docs/patch-notes`의 마크다운을 리소스로 읽어 `GET /api/patch-notes`, `GET /api/patch-notes/{version}`으로 내려 준다. DB 없음
- 기존 패치 노트 3편의 머리를 front matter(버전·날짜·제목·한 줄 예고)로 바꾸고 1.1.0·1.2.0·1.2.1을 붙였다
- 패치 노트 양식(`TEMPLATE.md`)·`/patch-note` 스킬·규칙에 front matter와 버전 규칙을 넣었다

## Why

- 패치 노트를 저장소에서만 볼 수 있어 앱을 쓰는 사람은 무엇이 달라졌는지 알 길이 없었다. 게임처럼 버전과 함께 앱 안에서 보여 준다
- 이미 마크다운으로 쓰고 있으니 그 파일을 그대로 정본으로 두고, 코드와 같은 커밋으로 배포되게 했다(DB 안을 고르지 않은 이유는 아래 결정 사항)

## 결정 사항

- **화면은 A안(왼쪽 버전 목록 + 오른쪽 글)**. 버전 목록은 `v1.2`·`v1.1`처럼 앞 두 자리로 묶고, 글 끝에 이전·다음 버전 버튼
  - B안(한 줄 카드 펼치기)은 버전이 쌓이면 길어져서 고르지 않음
- **주소는 `/patch-notes` 하나**. 버전은 화면 안에서만 고르고 주소에 넣지 않는다(사용자 결정). 들어오면 최신 버전
- **글은 백엔드가 내려 준다. 원본은 마크다운 파일**(사용자 결정)
  - 정본은 지금처럼 `docs/patch-notes/YYYY-MM-DD_{feature}.md`. 빌드(`processResources`)가 `classpath:patch-notes/`로 복사하고, 백엔드는 처음 조회할 때 한 번 읽어 메모리에 둔다(`LichessOpeningBook`과 같은 방식)
  - DB 테이블·마이그레이션 없음. 글을 고치면 다시 배포해야 한다
  - DB 테이블 안은 기각: 글을 넣고 고칠 때마다 마이그레이션이나 관리용 API가 필요한데 관리 화면이 없다
- **파일 머리는 front matter**. 버전·날짜·제목·한 줄 예고를 여기로 옮기고, 본문의 `# ♞ … 업데이트` 제목 줄과 `> 📅` 예고 인용은 지운다(같은 내용을 두 번 쓰지 않도록)

  ```markdown
  ---
  version: 1.2.0
  date: 2026-12-12
  title: 오프닝 바리에이션별 보기
  summary: 오프닝 아래에서 바리에이션별로 게임이 나뉘어요.
  ---

  ## ✨ 패치 하이라이트
  …
  ```

  - 값은 한 줄 `키: 값`. 따옴표·여러 줄 없음 → YAML 라이브러리 없이 읽는다
  - `TEMPLATE.md`·`/patch-note` 스킬도 이 형식으로 바꾼다
- **버전 규칙** — 종류는 버전 숫자에서 정해진다(따로 적지 않는다)
  - `x.0.0` 대규모 업데이트(`MAJOR`): 로그인·계정처럼 앱 전체가 달라질 때만
  - `x.y.0` 업데이트(`MINOR`): 새 기능. 퍼즐처럼 상단 메뉴가 하나 생기는 정도도 여기
  - `x.y.z` 패치(`PATCH`): 버그 수정·판정 조정
  - 기존 글: 1.1.0 전술 퍼즐, 1.2.0 오프닝 바리에이션별 보기, 1.2.1 탁월수 판정. 1.0.0 첫 버전 글은 새로 쓴다
- **N 표시**: 마지막으로 본 버전보다 새 버전이 있으면 상단 메뉴 **패치 노트** 옆에 `N`
  - 본 버전은 브라우저 `localStorage`(zustand `persist`)에 둔다. 퍼즐 풀이 기록처럼 브라우저마다 따로
  - 처음 온 브라우저는 최신 버전을 본 것으로 조용히 기록한다(처음부터 N이 뜨지 않게)
  - 패치 노트 화면을 열면 최신 버전을 본 것으로 기록한다
- **꼬리말에 현재 버전**: `Chessriend v1.2.1 — 내 게임이니까 …`, 버전을 누르면 패치 노트. 목록을 못 받으면 버전 없이 원래 문구
- **마크다운은 프론트가 그린다**: `react-markdown` + `remark-gfm`(표) 새 의존성. 패치 노트 양식에 맞춰 요소별로 모양을 바꾼다
  - 하이라이트 절의 표 → 카드 3칸 / `> 💬 **개발자 코멘트**` 인용 → 말풍선 상자 / `` `[분석]` `` → 영역 태그 / `※`로 시작하는 문단 → 작은 글씨 / `**확인 사항**`으로 시작하는 문단 → 상자 / `---` → 숨김 / `###` 제목의 ` — ` 뒤(위치) → 흐린 글씨

## 계약

| 엔드포인트 | 요청 | 응답 (null 허용) | 에러 |
|---|---|---|---|
| `GET /api/patch-notes` | 없음 | `[{ version, type, date, title, summary }]` — 최신 버전부터. `version` `"1.2.1"`, `type` `MAJOR`·`MINOR`·`PATCH`, `date` `"2026-12-12"`. null 없음 | — |
| `GET /api/patch-notes/{version}` | `version` 예 `1.2.0` | `{ version, type, date, title, summary, content }` — `content`는 머리를 뺀 마크다운 본문. null 없음 | 400 버전 형식 아님(`abc`, `1.2`), 404 `PatchNoteNotFoundException` |

- 버전 비교는 숫자로: `1.10.0` > `1.9.0`
- 목록은 상단 메뉴 N 표시와 꼬리말 버전에도 쓴다. 모든 화면에서 한 번 받고 다시 받지 않는다(`staleTime: Infinity`, 글은 배포할 때만 바뀐다)
- 형식 오류(머리 빠짐, 버전 형식 틀림, 버전 중복)는 실제 `docs/patch-notes` 파일을 모두 읽는 테스트가 잡는다
- **둘 곳**: 최상위 컨텍스트 `patchnote/`(자기 화면이 있고 `game`이 몰라도 된다 — `architecture.md`). 프론트는 `features/patchnote/`
- **DB**: 없음
- **BE↔FE 값 계약**: `PatchType`(`MAJOR`·`MINOR`·`PATCH`) ↔ `features/patchnote/types/patchNote.ts` `PatchType` + 라벨(대규모 업데이트·업데이트·패치). `be-fe-sync.md` 표에 한 줄 더한다

## 백엔드 (`patchnote/`, 신규 컨텍스트)

| 파일 | 내용 |
|---|---|
| `domain/PatchVersion.kt` | `큰.중간.작은` 값 객체. `parse`(정규식 `\d+.\d+.\d+`, 넘치는 숫자도 `IllegalArgumentException`), 숫자 비교(`Comparable`), `type` — `x.0.0` MAJOR / `x.y.0` MINOR / 그 밖 PATCH. 같은 파일에 `enum PatchType` |
| `domain/PatchNote.kt` | 버전·날짜·제목·한 줄 예고·본문. 제목·예고가 비면 `require` 실패 |
| `port/out/PatchNoteSource.kt` | `findAll()` — 순서 없음, 버전은 서로 다름 |
| `port/in/GetPatchNotesUseCase.kt` | `getAll()`(최신부터), `get(version)` |
| `application/PatchNoteService.kt` | 정렬, 없는 버전이면 `PatchNoteNotFoundException` |
| `adapter/out/markdown/PatchNoteMarkdown.kt` | front matter 파싱. BOM·CRLF 허용, 첫 줄 `---`와 닫는 `---` 필수, `키: 값`을 첫 `:`에서 자른다(값 안 `:` 유지), 네 키 필수·모르는 키 무시, 날짜 오류는 `date`를 이름에 넣어 알린다. `requireUniqueVersions` |
| `adapter/out/markdown/ClasspathPatchNoteSource.kt` | `classpath*:patch-notes/*.md`를 `by lazy`로 한 번 읽는다. 형식 오류는 `IllegalStateException`(500)으로 감싼다 — 요청 탓이 아니라서 400이 아니다 |
| `adapter/in/web/PatchNoteController.kt` · `PatchNoteResponse.kt` | `suspend` 두 개. 목록 응답에는 `content`를 넣지 않는다 |
| `shared/exception/Exceptions.kt` | `PatchNoteNotFoundException : NotFoundException` → 404 (핸들러 추가 없음) |
| `build.gradle.kts` | `processResources`가 `docs/patch-notes/20??-??-??_*.md`만 `patch-notes/`로 복사(TEMPLATE·EXAMPLES·GLOSSARY 제외) |

- 처음 조회할 때 jar 리소스 몇 KB를 한 번 읽는 블로킹이 이벤트 루프에서 일어난다. `LichessOpeningBook`과 같은 방식이라 그대로 뒀다
- 버전 경로 변수 `1.2.0`의 점이 확장자처럼 잘리지 않는지 컨트롤러 테스트로 확인했다

## 프론트엔드 (`features/patchnote/`, 신규)

### 사용 흐름

1. 상단 메뉴 **패치 노트** → 최신 글이 열리고, 그 순간 최신 버전을 본 것으로 기록해 N이 사라진다
2. 왼쪽 목록에서 버전을 누르거나 글 끝 **이전 버전**·**다음 버전**으로 넘긴다. 바꾸면 화면 맨 위로 올라간다. 주소는 그대로 `/patch-notes`
3. 다른 화면에서 꼬리말의 `v1.2.1`을 눌러도 패치 노트로 온다

### 컴포넌트

| 파일 | 내용 |
|---|---|
| `PatchNotePage` | 제목(♜ 패치 노트) + 「현재 버전 v…」. 고른 버전은 `useState`(기본 최신). 로딩(목록 뼈대 + 스피너) / 오류(「패치 노트를 불러오지 못했습니다.」 + 다시 시도) / 빈 목록(「아직 패치 노트가 없습니다.」). `md` 미만에서는 목록 위·글 아래로 쌓는다(`GameListPage`와 같은 방식) |
| `PatchNoteLnb` | `nav aria-label="버전 목록"`. `v1.2`처럼 둘째 자리까지 묶고 항목은 버전·짧은 날짜·제목 버튼, 고른 항목 `aria-current`. 아래에 「버전 읽는 법」. `PatchNoteLnbSkeleton` |
| `PatchNoteArticle` | 머리는 목록 응답으로 바로 그린다(본문을 기다리지 않음). 본문만 `usePatchNote`로 받아 로딩·오류를 따로 보인다. `nav aria-label="이전·다음 버전"` |
| `PatchNoteMarkdown` | react-markdown + remark-gfm. hast 노드를 보고 양식의 모양을 꾸민다 — 하이라이트 표(머리 칸이 모두 이모지로 시작 + 내용 한 줄) → 카드, `### 이름 — 어디서` → 위치를 amber 작은 글씨로, `※` 문단 → 회색 작은 글씨, `**확인 사항**` 문단 → 상자, `> 💬` 인용 → 개발자 코멘트 상자, `` `[분석]` `` → 영역 꼬리표, `---` 숨김. 제목은 한 단계씩 내려 그린다(글 제목이 `h2`라서) |
| | 실서버 확인 뒤 더한 것: 문단 안 줄바꿈 유지(`whitespace-pre-line` — 패치 노트는 문장마다 줄을 바꿔 쓴다), 제목·문단 맨 앞 이모지를 떼어 `mr-2` 간격(이모지 글꼴에서 공백이 좁아 「✨패치」처럼 붙어 보였다, 화면 읽기에서는 뺀다), 카드 격자는 `sm` 미만에서 한 줄에 하나 |
| `PatchNoteInline` | 한 줄 예고용 — 코드·굵게·기울임만 남긴다 |
| `PatchNoteBadges` | 버전 배지, 종류 칩(`TYPE_CHIP_COLORS: Record<PatchType, …>`), 「최신」 칩 |
| `PatchNoteNewBadge` | 메뉴 옆 **N**(`aria-hidden`) + 화면 읽기용 「새 패치 노트」 |
| `CurrentVersionLink` | 꼬리말 `v{최신}` 링크. 목록이 없으면 그리지 않는다 |

### 상태·API

- `api/` — `fetchPatchNotes`, `fetchPatchNote(version)`(`encodeURIComponent`), `patchNoteKeys`, `usePatchNotes`·`usePatchNote` 모두 `staleTime: Infinity`
- `stores/patchNoteStore` — zustand `persist`(`chessriend-patch-notes`), `lastSeenVersion`. `markSeen`은 더 새 버전일 때만 올린다
- `hooks/useUnreadPatchNote` — 처음 온 브라우저는 최신을 본 것으로 기록(N 안 띄움), 그 뒤로는 최신 > 본 버전이면 true
- `utils/patchVersion` — `compareVersions`(틀린 모양은 가장 오래된 것으로), `versionGroup`, `groupByMinor`, `formatPatchDate`(2026.12.12)·`formatPatchDateShort`(12.12), `PATCH_TYPE_LABELS`

### 다른 곳 변경

- `app/Layout.tsx` — 메뉴에 **패치 노트** + `PatchNoteNewBadge`, 꼬리말 `Chessriend <CurrentVersionLink /> — …`
- `app/router.tsx` — `patch-notes` 경로
- `test/mocks/` — `createPatchNoteSummary`·`createPatchNote`·`samplePatchNotes`, 목록·버전별 핸들러(없는 버전 404)
- `package.json` — `react-markdown` 10, `remark-gfm` 4

## 기존 패치 노트·문서

- `docs/patch-notes/` 3편: `# ♞ … 업데이트` 제목 줄과 `> 📅` 인용을 front matter로 옮겼다(1.1.0 전술 퍼즐, 1.2.0 오프닝 바리에이션별 보기, 1.2.1 탁월수 판정)
- **굵게 끊김 수정**: 1.1.0의 `**원본 게임에서 보기 →**를`이 별표째 그대로 보였다. CommonMark는 닫는 `**` 앞이 기호(→)이고 뒤에 글자가 붙으면 닫지 않는다. `**원본 게임에서 보기 →** 버튼을`로 고쳤다. `docs/guide.md`에도 같은 줄이 있어 함께 고쳤다
  - `remark-cjk-friendly`(한중일 굵게 규칙 확장)도 봤지만 GitHub 화면은 여전히 깨지므로 글을 고치는 쪽을 골랐다. 대신 `ClasspathPatchNoteSourceTest`에 검사를 넣어 다시 들어오지 못하게 했다
- `TEMPLATE.md` — 「버전 붙이는 법」, front matter 양식, 굵게 뒤 조사 규칙, 「앱 화면이 알아보는 모양」 표
- `.claude/skills/patch-note/SKILL.md`, `.claude/rules/patch-notes.md` — front matter·버전 정하기·테스트로 확인
- 그 밖: `CLAUDE.md`(컨텍스트 두 개), `.claude/rules/architecture.md`(첫 최상위 컨텍스트 사례), `be-fe-sync.md`(`PatchType` 행), `spring.md`·`shared/README.md`(예외 표), `testing.md`(DescribeSpec 컨트롤러 테스트 확인), `playwright.md`(화면 경로·API), `src/README.md`(트리·API 표), `patchnote/README.md`(신규), `frontend/README.md`, `frontend/CONVENTIONS.md`, `docs/architecture.md`, `docs/guide.md`(「패치 노트」 절), 루트 `README.md`(기능 한 줄), `.claude/rules/docs.md`(작업내역 영역 `patch-notes/`)

## 테스트

| 테스트 | 개수 | 다루는 것 |
|---|---|---|
| `PatchVersionTest` | 17 | 파싱(앞뒤 공백, `toString` 왕복, `1.2`·`1.2.3.4`·`abc`·`v1.2.0`·`1.-2.0`·빈 값·`1..0`·Int 넘침 거부), 종류 판정(`2.0.1`은 패치), 숫자 비교(1.10.0 > 1.9.0, 앞자리 우선) |
| `PatchNoteMarkdownTest` | 15 | 정상 파싱, CRLF·BOM, 값 안의 `:`, 모르는 키, 본문 안 `---`, 키·닫는 줄 빠짐, 잘못된 날짜, 버전 중복 |
| `PatchNoteServiceTest` | 4 | 최신부터 정렬, 빈 목록, 버전 조회, 없는 버전 404 예외 |
| `ClasspathPatchNoteSourceTest` | 9 | **실제 글 전체** — 형식, 낸 버전 포함, 본문에 옛 머리 없음, 굵게 끊김 없음, `docs/patch-notes` 날짜 글 수 = 리소스 수 / 굵게 끊김 판정 함수 경우들 |
| `PatchNoteControllerTest` | 5 | 목록 JSON(`type`, `date` 문자열, `content` 없음), 빈 목록, 점 있는 버전 경로, 404, 틀린 모양 400(유스케이스 호출 안 함). DescribeSpec + SpringExtension + `@Primary` MockK — 이 방식의 첫 컨트롤러 테스트 |
| 프론트 `features/patchnote` | 51 | 버전 유틸, store(앞으로만), 안 읽음 훅(첫 방문), 마크다운 꾸밈 요소별·줄바꿈·이모지 간격, 페이지(최신 기본·묶음·고르기·이전/다음·markSeen·로딩·오류·빈 목록·본문만 오류), N 표시, 꼬리말 링크 |

## 검증 (`/verify`)

| 단계 | 돌린 것 | 결과 |
|---|---|---|
| 타깃 테스트 | 백엔드 5개 클래스 / 프론트 전체 `vitest run` | 50 통과 / 49 파일 443 통과 |
| 정적 검사 | `tsc -b`, `pnpm lint`, `pnpm build` | 통과 (번들 크기 경고는 원래 있던 것) |
| API | `curl` 목록·`1.2.1`·`1.9.0`(404)·`1.2`(400)·Vite 프록시 | 기대대로 |
| 실서버 Playwright | 8082 백엔드 + 5174 Vite(검증용 설정) | N 표시(본 버전 1.1.0) → 메뉴 클릭 → 최신 1.2.1, N 사라짐·`lastSeenVersion` 1.2.1 / 1.2.0·1.1.0 전환, 이전·다음 / 다크 모드 / 390px 폭 / 콘솔 오류 0(시안 서버 favicon 404 1건은 다른 페이지), `/api` 요청 모두 200 |

실서버에서 찾아 고친 것: 문단 안 줄바꿈이 사라짐, 이모지와 제목이 붙어 보임, 1.1.0 굵게 끊김, 좁은 화면에서 목록·글이 나란히 서서 글이 한 글자씩 꺾임(가로 넘침 469px → 390px), 하이라이트 카드 3칸이 좁은 화면에서 눌림.

## 주의 / 후속

- 글을 고치면 다시 빌드·배포해야 화면에 나온다(실행 중 서버는 처음 읽은 것을 계속 쓴다)
- 상단 메뉴가 좁은 화면(390px)에서 「내/게임」처럼 꺾인다. 메뉴 4개일 때부터 있던 문제이고 이번에 하나 늘었다. 헤더를 따로 손볼 때 같이 본다

## 패치 노트

- `docs/patch-notes/2026-12-12_patch-notes.md` — **1.3.0**. 「상단 메뉴 **패치 노트**에서 버전별 패치 노트를 확인할 수 있어요」 한 줄. 만든 사람 말("패치노트를 확인할 수 있어요 정도로")대로 개발자 코멘트 없이 짧게
- `docs/patch-notes/2026-11-09_first-version.md` — **1.0.0 첫 버전**(새로 씀). 날짜는 1.1.0 직전 마지막 병합일(PR #33 수 시계)로 사용자가 골랐다. 그날까지 있던 화면 라벨만 썼다(그 커밋에서 라벨을 찾아 확인). 개발자 코멘트 없음
- 용어집(`GLOSSARY.md`): 상단 메뉴 줄에 **패치 노트**, 패치 노트 화면 줄, 패치 종류(대규모 업데이트·업데이트·패치) 줄, 「쓰지 않는 말」에 메이저·마이너·핫픽스·chore — 사용자가 고름(2026-12-12)
