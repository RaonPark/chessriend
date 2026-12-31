# fix: 체크당한 킹 표시

브랜치: `fix/check-highlight` · 범위: 프론트엔드 (API·DB 변경 없음)

## 증상

- **어디서**: 복기 보드, 퍼즐 풀이 보드, 퍼즐 분석 보드
- **무엇을 하면**: 체크인 장면으로 가거나 체크하는 수를 두면
- **기대**: 체크당한 킹 주변이 빨갛게 보인다
- **실제**: 킹 칸에 아무 표시가 없다

## 원인

- `GameBoard.tsx`, `PuzzleBoard.tsx`가 칸 스타일(`squareStyles`)에 방금 둔 수·선택·힌트만 넣고, 체크인지는 계산하지 않았다. react-chessboard도 체크를 표시해 주지 않는다.

## What

- `utils/check.ts`(새 파일): 체크당한 킹의 칸을 찾는 `checkedKingSquare(fen)`과 붉은빛 스타일 `CHECK_STYLE`. 두 보드가 함께 쓴다.
- 체크와 체크메이트 모두 표시한다. 메인라인, 변형선, 퍼즐이 같다.

## Why

- **칸 전체를 칠하지 않고 킹 뒤에서 번지는 빛**: 「킹 주변」이라는 요청에 맞고 리체스와 같은 모양이다. 방금 둔 수(칸 전체 노랑), 퍼즐의 틀린 수(칸 전체 벽돌색)와 헷갈리지 않는다.
- **디자인 토큰(`loss` 벽돌색) 대신 선명한 빨강**: 벽돌색은 보드의 어두운 칸(`#b58863`)에 묻힌다.
- **`backgroundImage` 레이어**: 킹을 골랐을 때의 선택 색, 퍼즐 힌트 테두리와 함께 보인다. `background` 단축 속성을 쓰지 않는 이유는 `moveHints.ts` 주석에 있다.

## 그대로인 것

- 게임 목록의 작은 보드(`MiniBoard`)와 오픈페이지 예시 보드(`ExampleBoard`)에는 넣지 않았다. 두 보드는 react-chessboard를 쓰지 않는 그림이다.

## 테스트

- 고치기 전 실패 → 고친 뒤 통과
  - `GameBoard.test.tsx` 「체크인 장면이면 체크당한 킹의 칸도 강조한다」(`d1,h5`만 강조되고 `e8`이 없었다), 「변형선에서 둔 체크에도 표시한다」, 「체크당한 킹을 골라도 체크 표시가 선택 표시와 함께 남는다」
  - `PuzzleBoard.test.tsx`(새 파일) 「체크인 장면이면 체크당한 킹의 칸도 강조한다」, 「힌트가 체크당한 킹을 가리키면 힌트 테두리와 체크 표시가 함께 보인다」
- `check.test.ts`: 백·흑 체크, 더블 체크, 체크메이트, 스테일메이트, 잘못된 FEN
- 브라우저(Playwright, API 응답은 흉내): 백·흑 시점, 밝은·어두운 칸, 킹을 고른 상태, 체크가 풀린 뒤, 퍼즐 풀이·분석 보드. 콘솔 에러 0건

## Key files

- `frontend/src/features/game/utils/check.ts`
- `frontend/src/features/game/components/GameBoard.tsx`
- `frontend/src/features/puzzle/components/PuzzleBoard.tsx`
