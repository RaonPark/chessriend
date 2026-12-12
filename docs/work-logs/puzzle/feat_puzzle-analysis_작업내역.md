# 퍼즐을 푼 뒤 분석 보드 · 원본 게임으로 가기

## 요청
- 퍼즐을 풀고 나면 **분석** 버튼으로 그 자리에서 분석 보드처럼 쓸 수 있게 한다. 기보는 퍼즐 수순(상대 실수 + 정답)만 두고 그 수순을 평가하며, 정답 뒤에도 수를 이어 두고 분석할 수 있다.
- **경기 보러 가기** 버튼은 그 게임의 퍼즐 장면으로 복기 화면을 연다. 실전에서 찾은 퍼즐이면 그대로 열고, 놓친 퍼즐이면 정답 수순을 변형선으로 넣어 저장을 권한다.
- 시안 검토 중 함께 정한 퍼즐 화면 정리
  - 오른쪽 카드 머리 줄(상대 이름·레이팅, 시간 분류·날짜, 진행 점)을 뺀다. 진행 점은 정답 길이를 미리 알려 주는데, 퍼즐은 몇 수까지 봐야 하는지 정해져 있지 않다.
  - 한 줄에 놓인 버튼은 크기를 맞춘다.
  - 결과 카드는 체크와 아래 글자의 시작점을 맞추고, 「정답」 줄 아래 간격을 넓히고, 테마 칩은 오른쪽 위에 둔다.

## 시안
`docs/mockups/puzzle-analysis-ui.html`. 상태 ⓪ 풀이 중 · ① 풀고 난 뒤 · ②③④ 분석 · ⑤ 경기 보러 가기, 안 A·B.

| 정한 것 | 결정 |
|---|---|
| 버튼 배치 | **B안** — 「경기 보러 가기」는 결과 카드 맨 아래(옛 「원본 게임에서 보기 →」 링크 자리), 아래 줄은 같은 크기 3칸 [다시 풀기][분석][다음 퍼즐] |
| 분석 중 최선수 화살표 | 설정(**최선수 화살표**)을 따른다. 최선수 이름과 점수는 패널 위에 늘 나온다 |
| 놓친 퍼즐의 변형선 | ~~복기 화면 위에 안내를 띄우고~~ → 기보 위에 **변형선 저장** 버튼만 둔다(구현 중 안내 문구를 보고 바꿈). 한 번 누르면 서버까지 저장 |
| 버튼이 보이는 때 | 퍼즐이 끝나면 늘(정답·실패·정답 보기) |
| 변형선 줄 | 왼쪽 세로 색 줄 없이 연한 남색 배경만 |

## 계약
백엔드는 바뀌지 않는다. API·DB·백엔드↔프론트 값 모두 그대로이고, 복기 화면 주소에 쿼리 하나가 는다.

| 무엇 | 내용 |
|---|---|
| 복기 화면 주소 | `/games/{id}?move={N}&line={uci,uci,…}` |
| `move` | 상대 실수의 ply(0부터) = 퍼즐 `moveIndex − 1`. 그 수를 둔 직후(퍼즐 시작 장면)로 연다. 이전과 같다 |
| `line` (새) | 퍼즐 정답(UCI, 쉼표로 구분). **실전에서 놓친 퍼즐(`foundInGame = false`)일 때만** 붙인다. `move`가 없거나, UCI 모양이 아닌 값이 하나라도 있으면 무시한다 |
| `line` 처리 | `move` 장면에서 차례로 둔다. 둘 수 없는 수가 나오면 그 앞까지만 쓴다. 실전 수순과 같으면 변형선을 만들지 않는다. 같은 자리에서 시작해 이 수순으로 시작하는 저장된 변형선이 있으면 그 변형선을 열고(버튼 없음), 없으면 저장 전 변형선으로 넣고 **변형선 저장** 버튼을 둔다. 보드는 분기 장면(퍼즐 시작 장면)을 보여 준다 |
| 저장 | 기존 `PUT /api/games/{id}/annotations` 그대로 — **변형선 저장** 버튼은 변형선 저장(`saveCurrentVariation`) + 메모 저장을 한 번에 한다 |

## 구현

프론트만 바뀐다. 백엔드·DB·API 응답 모양은 그대로다.

### 퍼즐 화면 (`features/puzzle`)

| 무엇 | 내용 |
|---|---|
| 패널 머리 줄 삭제 | `PuzzleSolver`의 `PanelHeader`(상대·레이팅, 닉네임·시간 분류·날짜, 힌트 배지, 진행 점)를 지웠다. 진행 점을 그리던 `puzzleSession.playerProgress`도 쓰는 곳이 없어져 지웠다. 힌트를 썼는지는 풀이 중엔 눌린(비활성) **힌트** 버튼으로, 끝나면 결과 카드의 **힌트 사용**으로 보인다 |
| 같은 크기 버튼 | 아래 버튼 줄을 `grid-cols-3` + `h-10 w-full`로. 풀이 중 [힌트][정답 보기][건너뛰기], 끝나면 [다시 풀기][분석][다음 퍼즐]. 건너뛰기는 아이콘만 있던 것을 글자+아이콘으로. 버튼 클래스는 분석 보드와 함께 쓰려고 `puzzle/constants.ts`(`PUZZLE_PRIMARY_BUTTON`·`PUZZLE_SECONDARY_BUTTON`)로 옮겼다 |
| 결과 카드 | 첫 줄 왼쪽 아이콘+정답/실패+힌트 사용, 오른쪽 위 테마 칩(없으면 「전술 테마 없음」). 그 아래 `mt-4`로 띄우고 실전에서 찾은/놓친 수, 정답 수순, 전체 폭 **경기 보러 가기**. 글자는 아이콘 왼쪽 선에서 시작한다 |
| 분석 보드 `PuzzleAnalysis` | **분석**을 누르면 보드와 패널이 통째로 바뀐다(✕ **분석 끝내기**로 결과로 돌아옴, 풀이 상태는 그대로). 평가 막대 + 보드 + 처음/이전/다음/끝 버튼·`←`/`→`. 보드는 늘 둘 수 있고 양쪽 수를 다 둔다. 최선수 화살표는 설정 `showBestMoveArrow`를 따른다. 패널: 분석 칩, 엔진 줄(로딩 / 「퍼즐 수순 분석 중 n/m」 / 「Stockfish · depth N」 + 최선수 SAN·점수), 분석 기보, 조작 안내, [경기 보러 가기][다음 퍼즐] |
| 수순 모델 `utils/analysisLine` | 순수 함수. 메인라인 = 정답 수순, 사용자 수순은 **하나만**(`start` = 갈라진 메인라인 위치). 다음 수와 같으면 따라가고, 다르면 그 자리에서 새 수순(이전 것은 버림), 수순 중간에서 다르게 두면 뒤를 자르고 잇는다. 정답 끝에서 둔 수는 「이어 둔 수」로 같은 줄에, 정답 중간에서 갈라진 수는 그 줄 아래 한 줄로(`buildAnalysisRows`) |
| 분석 기보 `PuzzleAnalysisMoveList` | 상대 실수 + 정답만(게임 앞 수순은 없음). 칸마다 그 수 뒤 장면의 평가(`formatScore`: `+0.3`·`-M2`·메이트된 장면 `1-0`/`0-1`), 아직이면 `…`. 상대 실수 칸의 평가 = 퍼즐 시작 장면의 평가 |
| 엔진 `hooks/usePuzzleEngine` | 퍼즐 수순 장면(시작 + 정답 수마다)을 차례로 평가해 FEN별로 모으고, 그다음 지금 장면을 평가한다. 한 탐색이 끝나야(bestmove) 다음 장면을 맡긴다. 이미 평가한 장면으로 돌아오면 모아 둔 값을 쓴다 |
| 「경기 보러 가기」 주소 `utils/gameLink` | `/games/{id}?move={moveIndex−1}`, 실전에서 놓친 퍼즐이면 `&line=정답 UCI` |
| `PuzzleBoard` | `arrows` prop(최선수 화살표) |

### 복기 화면 (`features/game`)

| 무엇 | 내용 |
|---|---|
| `utils/lineParam` | `parseLineParam`(UCI 모양 검사, 하나라도 틀리면 무시) · `playUciLine`(둘 수 없는 수 앞까지 SAN·FEN) |
| `boardStore.openLine(start, ucis)` | 계약의 `line` 처리 — 실전 수순과 같으면 그 장면만, 같은 자리·같은 수순으로 시작하는 저장된 변형선이 있으면 그 변형선을 갈라진 자리(-1)로, 없으면 저장 전 변형선을 갈라진 자리로 |
| `GameDetailPage` · `GameViewer` | `line`을 읽어(`move`가 있을 때만) `initialLine`으로 넘긴다. `GameViewer`는 기보·메모를 불러오는 두 effect **뒤에** `openLine` effect를 둔다(저장된 변형선을 찾아야 해서). 기보를 다시 불러오면 변형선이 지워지므로 같은 의존성(`moves`)으로 다시 연다 |
| `PuzzleLineSaveButton` | 넣은 정답 수순이 저장 전 변형선으로 남아 있는 동안(갈라진 자리·첫 수들이 정답과 같음·`activeVariationIndex < 0`) 기보 위에 **변형선 저장**. 누르면 `saveCurrentVariation()` + 서버 저장(Ctrl+S와 같은 `onSaveAnnotations`). 저장하거나 변형선을 나가면 사라진다. 보일지는 스토어 상태에서 계산한다(effect에서 setState 하지 않음) |
| `MoveList` 스크롤 | 변형선의 갈라진 자리(첫 수 앞)에서는 스크롤할 칸이 없어, `?move=82&line=`으로 열면 기보가 1수에 머물렀다. 갈라진 자리면 변형선 상자(분석이 없어 상자가 없으면 갈라진 수 칸)로 스크롤한다 |
| `useStockfish` | `onResult(fen, result)` 옵션(탐색이 끝날 때마다), `evaluationFen`(`evaluation`이 어느 포지션 값인지 — info·bestmove에서 `evaluation`과 함께 갱신) |
| 공개 경로 | `game/index.ts`에 `useStockfish`·`EvalResult`·`EvalBar`·`bestMoveArrow`·`formatNumberedMove`·`MOVE_SYMBOLS`·`BoardArrow`, 새 `settings/index.ts`에 `useSettingsStore`. 새 코드는 다른 기능을 index로만 가져온다. 이참에 고친 두 파일(`PuzzleSolver`의 `moveNumber`, `GameViewer`의 `settingsStore`)도 index로 바꾸고, 쓰지 않게 된 `timeCategory` import가 빠져 다른 기능 내부 import는 7곳 → 4곳 |

## 의사결정

| 결정 | 이유 |
|---|---|
| 분석 보드를 퍼즐 화면 안에서 바꿔 끼운다(새 주소 없음) | 풀이 상태를 그대로 두고 ✕로 결과에 돌아오게 하려고. 새로고침하면 다음 퍼즐이 나오는 것은 퍼즐 화면과 같다 |
| 사용자 수순은 하나만 | 시안에서 정한 대로. 여러 갈래를 두면 퍼즐 카드가 복기 화면 수준으로 무거워진다. 여러 갈래는 **경기 보러 가기**로 복기 화면에서 |
| 엔진 탐색을 도중에 끊지 않는다 | `useStockfish`는 `stop` 뒤 이전 탐색의 info가 새 FEN 기준으로 해석될 수 있다. 장면별로 모아 두는 캐시에 섞이면 틀린 값이 남으므로, 한 탐색이 끝난 뒤에만 다음 장면을 맡긴다. 지금 장면이 늦게 평가되는 대신 값이 틀리지 않는다 |
| `evaluatingFen` 대신 `evaluationFen` | 실서버에서 새 장면을 맡긴 직후 첫 info가 오기 전, 이전 장면의 값이 지금 장면 값처럼 보일 수 있었다. 값과 그 장면을 함께 갱신해 어느 장면 값인지 확실하게 했다 |
| 안내 글 없이 **변형선 저장** 버튼만 | 구현 후 사용자가 안내 문구(「퍼즐 정답 수순을 변형선으로 넣었습니다. / 실전에서 놓친 수입니다. …」)가 별로라고 해서 버튼만 남겼다. 닫기(✕)도 함께 뺐다 — 원치 않으면 변형선을 나가면(Esc) 버튼도 사라진다 |
| 첫 수가 실전과 같은 `line`은 따로 다루지 않는다 | `line`은 실전에서 놓친 퍼즐(첫 수가 실전 수와 다름)에만 붙는다. 수순 전체가 실전과 같을 때만 변형선을 만들지 않는다 |
| 복기 화면 이동은 `?move=&line=` 주소로 | 새로고침·뒤로 가기·링크 공유가 그대로 된다. 스토어로 넘기면 새로고침에서 사라진다 |

## 테스트

| 파일 | 다루는 것 |
|---|---|
| `puzzle/utils/__tests__/analysisLine.test.ts` (새, 22) | 정답 메인라인·둘 수 없는 수, 따라가기·이어 두기·중간에서 갈라지기·잘라 내고 잇기·수순 하나만, 커서 이동(이어 둔 수로 들어가기·갈라진 자리로 돌아오기·끝), 다음 수 ply, 기보 줄(이어 붙기·아래 줄·시작 장면에서 갈라짐) |
| `puzzle/hooks/__tests__/usePuzzleEngine.test.ts` (새, 4) | 퍼즐 수순 먼저·지금 장면 다음, 진행 수, 모아 둔 값 재사용, 탐색 중 값은 그 장면일 때만 |
| `puzzle/utils/__tests__/gameLink.test.ts` (새, 3) · `puzzleFormat.test.ts` (+3) | 놓친/찾은 퍼즐 주소, 빈 정답 / 점수 표기 |
| `puzzle/components/__tests__/PuzzlePage.test.tsx` | 머리 줄·진행 점 없음, 버튼 셋, 끝난 뒤 [다시 풀기][분석][다음 퍼즐], 경기 보러 가기 주소(놓친·찾은), 분석 → 퍼즐 수순만 담은 기보·양쪽 수 두기·이전 수·기보 칸·`→`·✕로 복귀. 브라우저 Stockfish는 로딩 중 대역 |
| `game/utils/__tests__/lineParam.test.ts` (새) · `boardStore.test.ts` (+7) | `line` 모양 검사·재생 / `openLine`: 저장 전 변형선·저장·저장된 변형선 열기·실전과 같음·둘 수 없음·없는 수 번호·중간에 둘 수 없음 |
| `game/components/__tests__/GameDetailPageMoveParam.test.tsx` (+6) · `MoveList.test.tsx` (+2) | 주소 → 변형선·버튼, 저장 → PUT 본문·버튼 사라짐, Esc → 버튼 사라짐, 저장된 변형선이면 버튼 없음, `move` 없음·UCI 아님 무시 / 갈라진 자리 스크롤(고치기 전 실패 확인) |

## 검증

| 단계 | 돌린 것 | 결과 |
|---|---|---|
| 프론트 전체 | `pnpm test:run` | 53파일 496개 통과 |
| 린트·빌드 | `pnpm lint` · `pnpm build` | 통과 (500kB 청크 경고는 이전부터) |
| 실서버 Playwright | 퍼즐 → 정답 보기 → 결과 카드 → 분석(퍼즐 수순 4장면 평가 후 depth 18) → 정답 뒤 이어 두기 → 정답 중간에서 갈라지기(+M3) → 경기 보러 가기(`?move=82&line=f8g7,f6e6,g7b2`) → 변형선·버튼 → 변형선 저장(PUT 200) → 새로고침 후 저장된 변형선이 열리고 버튼 없음 | 통과. 콘솔 에러는 작업 중 파일 이름을 바꿔 생긴 Vite HMR 404 2건뿐 |

## 변경 파일

- 퍼즐: `components/PuzzleSolver.tsx` · `PuzzleAnalysis.tsx`(새) · `PuzzleAnalysisMoveList.tsx`(새) · `PuzzleBoard.tsx` · `PuzzleIcons.tsx`, `hooks/usePuzzleEngine.ts`(새), `utils/analysisLine.ts`(새) · `gameLink.ts`(새) · `puzzleFormat.ts` · `puzzleSession.ts`, `constants.ts`(새)
- 게임: `components/GameDetailPage.tsx` · `GameViewer.tsx` · `MoveList.tsx` · `PuzzleLineSaveButton.tsx`(새), `stores/boardStore.ts`, `hooks/useStockfish.ts`, `utils/lineParam.ts`(새), `index.ts`
- 설정: `settings/index.ts`(새)
- 패치 노트: `docs/patch-notes/2026-12-12_puzzle-analysis.md`(1.4.0 — 새 기능 두 줄 + 개선 한 줄, 개발자 코멘트는 사용자가 답한 말을 맞춤법만 고쳐 옮김). 용어집에 **분석 보드**를 더했다(사용자가 고름). 용어집 `GLOSSARY.md`는 화면 라벨만 맞췄다(퍼즐 버튼 줄에 **건너뛰기**·**분석**·**경기 보러 가기**, 해요체로 남은 문구 목록에서 `PuzzleSolver.tsx`(테마 없음) 제거 — 「전술 테마 없음」으로 바뀜)
- 문서: `frontend/README.md`, `docs/guide.md`, `docs/code-structure-rules.md`, `frontend/CONVENTIONS.md`, `.claude/rules/react.md`·`playwright.md`, 시안 `docs/mockups/puzzle-analysis-ui.html`(⑤를 버튼만으로)
