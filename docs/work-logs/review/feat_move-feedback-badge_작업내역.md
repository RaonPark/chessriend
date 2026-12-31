# 수 피드백 아이콘을 종이 딱지로 통일

> 브랜치 `feat/move-feedback-badge`(2026-12-31). 시안 `docs/mockups/move-feedback-ui.html`의 B안. 프론트엔드만 바뀌었다.

## What

- 수 분류 기호(`!!` `!` `??` `?` `?!` `!?`)를 어디서나 같은 모양의 딱지로 그린다.
- 분류 색을 Tailwind 기본색에서 `index.css` 토큰으로 바꿨다. `brilliant`·`only`·`inaccuracy`·`interesting`과 딱지 바탕 `mark-paper`를 더했고, `blunder`·`mistake`는 있던 토큰을 쓴다.
- 흥미로운 수(`!?`)도 보드 배지로 보인다. 엔진 분류가 있으면 엔진 분류가 우선이고, 설정의 **수 피드백**이 꺼져 있으면 숨긴다.
- 퍼즐 보드의 ✓·✗도 같은 배지다. 괜찮은 수는 ✓에 점선 테두리다.
- 기보 칸의 분류 배경색을 없앴다.
- 분석 결과 표는 색 점과 영어 이름 대신 딱지와 한국어 이름을 쓴다.
- 기보·선수 정보 영역·평가 그래프의 툴팁도 한국어 이름이다. `MOVE_SYMBOLS`의 영어 `label`은 쓰는 곳이 없어져 지웠다. 사용 가이드의 「화면 표기」 칸과 용어집의 화면 라벨도 맞췄다.

## Why

- 같은 기호를 열 군데에서 따로 그려서 색, 기울기, 크기가 서로 달랐다. 보드·기보는 red·orange를, 게임 목록·퍼즐 메뉴는 `blunder`·`mistake` 토큰을 썼다.
- 부정확한 수의 라이트 색은 처음 시안(`#b3941c`)의 대비가 2.8:1로 낮아 `#807919`(4.3:1)로 바꿨다. 색조도 함께 옮겨 실수의 황토색과 구분된다.
- 퍼즐 배지는 칸 안쪽에, 복기 배지는 모서리에 있어 같은 표시로 보이지 않았다.

## 컴포넌트

| 컴포넌트 | 역할 | 쓰는 곳 |
|---|---|---|
| `MoveMark` | 줄 안의 작은 딱지. `kind`, `title` | `MoveList`, `PuzzleMoveList`, `PuzzleAnalysisMoveList`, `PlayerBar`, `GameBadges`, `PuzzleMistakeLnb`, `AnalysisSummary`, 오픈페이지 예시 |
| `BoardBadge` | 보드 위 배지. `kind`(분류·`good`·`decent`·`bad`), `square`, `orientation` | `GameBoard`, `PuzzleBoard`, `ExampleBoard` |
| `MoveChip` | 현재 수의 분류 칩 | `CommentPanel`, `ReviewExample` |

```tsx
<MoveMark kind="blunder" />
<BoardBadge kind="mistake" square="f7" orientation="white" /> {/* 보드와 크기가 같은 relative 상자 안에 */}
```

- 기호·이름·색 클래스는 `utils/moveSymbols.ts`에만 있다. 테두리와 연한 바탕은 `currentColor`에서 만들어 색마다 클래스를 따로 두지 않는다.
- `BoardBadge`는 크림 바탕이라 다크 모드에서도 밝은 색(`lightClassName`)을 쓴다. 평가 그래프의 점도 같다.
- `PuzzleBoard`는 `squareRenderer`로 칸을 직접 그렸는데, 배지를 보드 위에 겹치면서 필요 없어져 지웠다.

## 시안에 없어서 정한 것

- 저장된 변형선에서 `!?`를 붙인 수에도 보드 배지를 보인다.
- `!?` 버튼에 마우스를 올렸을 때의 색: 켜짐은 자두색 90%, 꺼짐은 자두색 10%(다크 15%).
- 변형선 줄에서 수와 딱지의 간격을 기보 칸과 같게(4px) 맞췄다.
- 분석 결과 표의 칸 너비는 지금 비율(1:1:1)을 그대로 뒀다. 시안(1.6:1:1)에는 머리글에 대국자 이름이 없다.
- 설정의 **수 피드백** 설명에 흥미로운 수를 더했다.

## 검증

| 단계 | 돌린 것 | 결과 |
|---|---|---|
| 테스트 먼저 | 새 테스트(`BoardBadge`, `GameBoard`, `AnalysisSummary`, `moveSymbols`, `PuzzlePage`)와 툴팁 테스트(`PlayerBar`, `EvalGraph`) | 바꾸기 전 실패 → 통과 |
| 전체 | `pnpm test:run`, `pnpm lint`, `tsc -b`, `vite build` | 74개 파일 772개 통과, 린트·타입 오류 0, 빌드 성공 |
| 화면 | Playwright로 API 응답을 흉내 내 시안과 대조 | 배지 폭 칸의 44%, 자리와 색이 시안 값과 같음. 라이트·다크 모두 복기, 퍼즐, 게임 목록, 오픈페이지를 봤다. 퍼즐 판정 5가지와 375px 폭은 라이트만 |

사용 가이드의 그림(`docs/images/guide/`)은 예전 모양 그대로다.

## 주요 파일

- `frontend/src/features/game/components/BoardBadge.tsx`, `MoveMark.tsx`, `MoveChip.tsx`
- `frontend/src/features/game/utils/moveSymbols.ts`, `frontend/src/index.css`
- `frontend/src/features/puzzle/components/PuzzleBoard.tsx`, `PuzzleMistakeLnb.tsx`, `frontend/src/features/puzzle/utils/mistakeFilters.ts`
- `frontend/src/features/openpage/components/ExampleBoard.tsx`, `ReviewExample.tsx`, `PuzzleExample.tsx`, `GamesExample.tsx`
