# Documentation Rules

- Write/update work logs for every task: `docs/work-logs/{영역}/{type}_{name}_작업내역.md`
- Filename: `{type}_{name}_작업내역.md` — 브랜치명 기반이되 `/`는 `_`로
  - 예: `feat_game-import_작업내역.md`, `fix_chesscom-import-latest-first_작업내역.md`, `chore_mcp-playwright-setup_작업내역.md`
  - type: `feat`/`feature`, `fix`/`bugfix`, `chore`, `update` 등
- 영역 폴더 — 유형은 파일 이름에 있으니 폴더는 **기능 영역**으로 나눈다. 여러 영역에 걸치면 분량이 가장 많은 쪽에 둔다

  | 폴더 | 넣는 작업 |
  |---|---|
  | `foundation/` | 프로젝트·도메인·프론트 초기 구축 |
  | `import/` | 게임 가져오기 (lichess·chess.com·PGN) |
  | `game-list/` | 게임 목록·필터·폴더 |
  | `review/` | 복기 화면 — 보드·기보·변형선·메모·시계 |
  | `analysis/` | 엔진 분석·수 분류(`!!` `!` `??` `?` `?!` `!?`)·분석 저장 |
  | `puzzle/` | 전술 퍼즐 |
  | `account/` | 로그인·계정·오픈페이지 |
  | `patch-notes/` | 앱 안의 패치 노트 화면·패치 노트 글 형식 |
  | `infra/` | 빌드·CI·DB 접근(jOOQ)·테스트 환경·모니터링·로깅 |
  | `repo/` | Claude 설정(규칙·훅·MCP)·README·문서 구조·라이선스 고지 |

  새 영역(예: 업적)이 생기면 폴더를 새로 만들고 이 표에 한 줄 더한다
- 작업내역은 당시 기록이다. 이후 코드가 바뀌어도 고치지 않는다(바뀐 규칙은 맨 위 `> 이후 변경` 인용으로만 알린다)
- Each entry must include:
  - **What** was changed
  - **Why** (decision rationale)
  - Key modified files
- Frontend work: document in detail (component descriptions, usage)
- Architecture changes: also update `docs/architecture.md`
- 사용자가 체감하는 변화가 있으면 패치 노트도: `docs/patch-notes/` (`TEMPLATE.md`)

## README 작성 기준

- 표의 설명 칸은 역할 한 줄(80자 안팎 목표)로 쓴다.
- 세부 동작·임계값·CSS 클래스·UI 문구는 코드(KDoc/TSDoc)·테스트·작업내역에 둔다.
- 어기면 버그가 나는 제약만 표 아래 `## 변경 시 주의사항`에 한 줄씩 남긴다.
- 구현 세부가 바뀔 때마다 덧붙이지 않고, 파일·역할·제약이 바뀔 때만 갱신한다.
