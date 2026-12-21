# 복기 화면(분석판) 개편 — 보드가 화면 높이에 맞고, 이름표는 패널로

시안: `docs/mockups/review-ui.html` (A안 확정, `#A-analyzed` · `#A-fresh` · `#A-analyzing` · `#A-variation`)

## What
- **배치**: 보드 한 변을 "남는 높이"와 "남는 폭" 중 작은 쪽에 맞춘다. 1440×790 창에서 보드 685px(기존 560px 고정), 보드와 패널이 스크롤 없이 한 화면에 들어온다.
- **대국자 이름표를 오른쪽 패널 맨 위로**: 위가 상대, 아래가 내 시점 색. 첫 줄은 킹·이름·레이팅·결과·시계, 둘째 줄은 잡은 기물·수 분류 개수·cp loss.
- **패널 한 장**: 머리(← 게임 목록 · 애칭 또는 오프닝 이름 · 탭) → 대국자 → 평가 그래프 → 도구 줄 → 기보 → 현재 수(분류·메모) → 수 이동 버튼.
- **새로 생긴 것**
  - 평가 그래프: 분석한 게임에서 수마다의 백 승률. 블런더·실수 자리에 점, 지금 보는 수에 세로선. 누르면 그 수로 이동.
  - 잡은 기물과 기물 점수 차이(`+1`).
  - 수 피드백: 방금 둔 수의 도착 칸에 분류 기호(`!!` `!` `??` `?` `?!`) 배지. **설정** 다이얼로그 「보드」의 **수 피드백**으로 켜고 끈다(기본 켬, 브라우저에 저장).
  - 방금 둔 수의 출발·도착 칸 강조.
  - 현재 수 옆에 분류 이름과 수 전후 평가(`평가 −2.3 → 0.0`).
- **색**: 옛 amber·gray 클래스를 stone·`brand`·`board-*`·`win`/`loss` 토큰으로 옮겼다(복기 화면이 마지막으로 남은 옛 화면이었다).

## Why
- 맥북(13~14인치) 브라우저에서 보드가 560px 고정이라 보드 아래 내 이름표가 화면 밖에 걸리고(752~794px / 화면 790px), 수 이동 버튼은 스크롤해야 보였다.
- 원인은 보드 크기가 화면 높이와 무관한 것이라, 이름표만 줄이는 대신 보드 크기 계산을 바꿨다.

## 참고한 화면
| 참고 | 가져온 것 |
|---|---|
| lichess 분석판 (`_uniboard.scss`) | 보드 = min(남는 폭, 남는 높이), 패널 높이를 보드에 맞춤, 이름을 보드 밖 정보 영역에 둠 |
| chess.com 분석 | 고정 요소 높이를 먼저 빼고 보드 크기를 정하는 계산식 |
| En Croissant (`Board.tsx`) | 컨테이너 쿼리 단위로 보드 크기 계산 |
| Chessify | 페이지 스크롤 없이 패널 안에서만 스크롤 |

## 설계 결정
| 항목 | 결정 | 이유 |
|---|---|---|
| A안(이름표를 패널로) vs B안(얇은 띠를 보드 위아래) | **A안** (사용자 확정) | 보드가 가장 커지고, 이름표가 보드 높이 계산에서 빠져 구조적으로 잘리지 않는다 |
| 보드 크기 계산 위치 | `index.css`의 `.review-layout`에 CSS 변수 `--board` | JS로 창 크기를 재지 않아도 되고, react-chessboard는 감싼 칸의 폭을 따른다 |
| 계산식 | `clamp(320px, min(100dvh − 105px, 100cqw − 432px), 880px)` | 105 = 상단 메뉴 57 + 본문 위아래 여백 48. 432 = 평가 막대 24 + 간격 28 + 패널 최소 380 |
| 900px 미만 | 한 열로 쌓고 패널 높이는 내용만큼, 기보는 최대 20rem | 좁은 화면은 어차피 스크롤한다 |
| 수 피드백 스위치의 범위 | **보드 배지만** 켜고 끈다 | 사용자 결정 — 기보의 기호와 현재 수의 분류 표시는 항상 보인다 |
| 수 피드백에 추천 수 | 넣지 않음 | 사용자 결정 — 저장된 분석에는 최선수가 없고, 변형선에서 라이브 Stockfish가 돈다 |
| 이름표의 0개 분류 | 적지 않는다 | `DESIGN_SYSTEM.md` "숫자는 값이 있을 때만". 패널 폭(약 455px)에서 한 줄에 들어가게 |
| 잡은 기물 그림 | 보드와 같은 기물 그림(react-chessboard `defaultPieces`) 20px. 같은 기물끼리는 겹쳐 묶고 종류가 바뀌면 띄운다 | 처음에는 유니코드 글리프(15px)로 했는데 작고 서로 붙어 잘 안 보였다(사용자 피드백). 다크 모드의 흑 기물에는 밝은 윤곽 |
| 잡은 기물 계산 | FEN에서 처음 개수 − 지금 개수 (`utils/material.ts`) | 수순을 다시 따라가지 않아도 되고 변형선에서도 그대로 맞는다. 승급으로 늘어난 기물은 0으로 막는다 |
| 수 피드백 배지 | 보드 위에 겹친 `absolute` 요소 (칸 좌표 → %) | react-chessboard 칸 스타일로는 칸 밖으로 걸치는 배지를 못 그린다. `pointer-events-none`이라 기물 조작을 막지 않는다 |
| 수 피드백 스위치의 위치 | 설정 다이얼로그 「보드」 (처음에는 도구 줄에 뒀다) | 사용자 결정. 도구 줄에서는 옆의 `?`(화살표 안내)가 수 피드백 설명처럼 보였다 |
| 화살표 안내 문구 | 보드 아래 줄 → 도구 줄 `?` 아이콘의 툴팁(`ArrowHelp.tsx`, 직접 그린 툴팁) | 보드 아래 줄이 세로 공간을 쓴다. 브라우저 기본 툴팁(`title`)은 마우스를 올려도 안 보여서 호버·포커스에 바로 뜨는 툴팁으로 바꿨다 |
| 수 이동 버튼의 현재 수 글자 | 없앰 | 바로 위 현재 수 영역이 같은 정보를 보여 준다 |
| 패널 머리의 오프닝 이름 | 대분류만 (`openingFamilyOf` — Ruy Lopez: Exchange Variation → Ruy Lopez) | 사용자 결정. 전체 이름은 **경기 정보** 탭과 마우스를 올리면 나오는 툴팁에 있다 |
| 수 피드백의 분류 이름 | 한국어(`MOVE_SYMBOLS[…].koLabel` — 탁월수·유일수·블런더·실수·부정확한 수) | 사용자 결정. 표기는 패치 노트 용어집을 따른다. 이름표·분석 표의 영어 라벨(`label`)은 그대로 |
| 애칭 바꾸기 | 이번에 넣지 않음 (시안의 연필 아이콘) | 기존대로 게임 목록 우클릭에서만 — 범위 밖 |

## 프론트엔드

### 새 파일
- `features/game/components/EvalGraph.tsx`
  - `<EvalGraph points totalMoves currentIndex onSelect />`
  - 전체가 버튼이다. 누른 가로 위치를 수 인덱스로 바꿔 `onSelect`를 부른다.
  - 점은 블런더·실수만(`data-testid="eval-graph-dot"`), 현재 수 세로선(`eval-graph-cursor`)은 시작 포지션에서 숨긴다.
- `features/game/utils/evalGraph.ts`
  - `whiteWinPercent(score, moverIsWhite)`: 백 관점 평가 → 백 승률. mate 0은 방금 둔 쪽이 이긴 것으로 본다.
  - `evalGraphPoints(analysis, moves)`: 그래프의 점.
  - `formatEvalScore(score)`: `+0.4` `−2.3` `M3` `−M2` `#`.
- `features/game/components/ArrowHelp.tsx` — 화살표 그리는 법 툴팁(`showBestMove`면 엔진 최선수 색도 안내).
- `features/game/utils/material.ts` — `materialFromFen(fen)`: 색별 잡은 기물(값이 큰 순)과 앞선 기물 점수.
- `features/game/utils/lastMove.ts` — `lastMoveSquares(fenBefore, san)`: 방금 둔 수의 출발·도착 칸.

### 바뀐 컴포넌트
- `GameViewer.tsx`: 배치를 `.review-shell` > `.review-layout`(보드 열 + 패널)로 다시 짰다. 패널 머리에 **게임 목록** 링크·애칭(없으면 오프닝 이름)·탭. 분석 전에는 그래프 자리에 안내 문구와 **게임 분석** 버튼, 분석 중에는 진행률.
- `GameDetailPage.tsx`: 위쪽의 목록 링크·애칭 줄을 패널 머리로 옮겼다(수가 없는 게임은 예전처럼 위에 둔다).
- `PlayerBar.tsx`: 두 줄 이름표. `material` prop 추가(`player-captured-{color}`). 0개 분류는 적지 않는다. 다크 모드의 흑 킹에 밝은 윤곽.
- `GameBoard.tsx`: `showMoveFeedback` prop — 메인라인의 분류된 수에서 도착 칸에 배지(`data-testid="move-feedback"`). 방금 둔 수 강조. 화살표 안내 줄 삭제.
- `CommentPanel.tsx`: 패널 아래에 붙는 현재 수 영역. 분류 칩(`move-feedback-label`)과 수 전후 평가.
- `MoveList.tsx`: 패널 남는 높이를 채우고 안에서 스크롤. 머리 줄(# 백 흑) 삭제, 현재 수는 보드 밝은 칸 색.
- `BoardControls.tsx`: 같은 크기 아이콘 버튼 4개(`aria-label` 처음으로·이전 수·다음 수·마지막으로).
- `EvalBar.tsx`·`AnalysisProgress.tsx`·`AnalysisSummary.tsx`·`GameInfoPanel.tsx`·`GameNote.tsx`·`PuzzleLineSaveButton.tsx`: 색 토큰만 옮김.

### 공용
- `index.css`: `.review-shell` `.review-layout` `.review-panel` `.review-moves`. **상단 메뉴 높이나 본문 여백을 바꾸면 105px도 함께 고친다.**
- `shared/components/Icon.tsx`: `chevronsLeft` `chevronsRight` `help` 추가.
- `features/game/utils/moveSymbols.ts`: `MOVE_SYMBOLS`에 `badgeClassName`(배지·칩 채움색).
- `features/settings/stores/settingsStore.ts`: `showMoveFeedback`(기본 `true`) · `setShowMoveFeedback`.

## 테스트
- 새 테스트: `utils/__tests__/material.test.ts` · `evalGraph.test.ts` · `lastMove.test.ts`, `components/__tests__/GameBoard.test.tsx` · `EvalGraph.test.tsx`
- 고친 테스트: `PlayerBar.test.tsx`(0개 분류를 적지 않음, 잡은 기물), `CommentPanel.test.tsx`(분류·평가 변화)
- `pnpm test:run` 569개 통과, `pnpm lint`·`pnpm build` 통과
- 실서버 확인(Playwright, 1440×790): 패널 아래 끝 766px로 화면(790px) 안, 라이트·다크, 기보·경기 정보 탭

## 남은 것
- ~~README 대표 사진과 가이드의 복기 화면 사진을 다시 찍어야 한다.~~ → 완료(2026-12-21, `docs/work-logs/repo/docs_guide-ui-refresh_작업내역.md` 4절). 사진은 `07-analyze`·`08-review`·`09-variation`·`10-game-info`로 번호를 다시 매겼다.
