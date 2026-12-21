# 분석을 마치고 게임 목록으로 돌아가면 미분석처럼 보이던 문제

> 브랜치 `fix/analysis-list-refresh`(2026-12-21). 패치 노트 1.5.1 `docs/patch-notes/2026-12-21_analysis-list-refresh.md`

## 증상
- **어디서**: 복기 화면(`/games/:id`) → 게임 목록(`/games`)
- **무엇을 하면**: 게임 목록에서 게임을 열어 **게임 분석**을 끝내고, 5분 안에 새로고침 없이 목록으로 돌아간다.
- **기대**: 그 게임 줄에 실수 개수 같은 분석 요약이 보인다.
- **실제**: 분석하지 않은 게임처럼 보인다. 새로고침하거나 5분이 지나야 보인다.
  - 예: 게임 `354165322321756160`. `game_analyses`에 depth 18 분석이 저장돼 있고 `GET /api/games`도 `analysisSummary`를 돌려줬다. 서버는 정상이었다.

## 원인
- `GameViewer.tsx`의 `handleStartAnalysis`는 분석이 끝나면(SSE `complete`) `gameKeys.detail(gameId)`만 무효화했다.
- 게임 목록(`gameKeys.lists()`, 줄마다 `analysisSummary`)과 오프닝 머리판(`gameKeys.openingSummary`, 내 쪽 cp loss 평균 `avgAcpl`)도 분석 결과를 담는다. 그런데 `staleTime` 5분(`app/providers.tsx`) 동안은 분석 전에 받은 캐시를 그대로 썼다.
- 보드에서 수를 움직인 것과는 상관없다. 일괄 분석은 백엔드가 저장된 기보로 돌리고, 보드 조작은 서버로 가지 않는다.

## 수정
- `frontend/src/features/game/components/GameViewer.tsx`: `onComplete`에서 `gameKeys.lists()`와 `gameKeys.openings()`도 무효화한다. `openings()`는 오프닝 머리판과 LNB 오프닝 묶음을 함께 덮는다. LNB 묶음은 분석과 상관이 없지만, 다시 받아도 가볍다.

## 재현 테스트
- `frontend/src/features/game/components/__tests__/GameViewer.test.tsx`
  - `분석을 마치면 목록과 오프닝 머리판을 다시 받는다 (돌아갔을 때 미분석으로 보이지 않게)`
  - 목록·오프닝 머리판 캐시를 미리 넣고, 「게임 분석」을 누른 뒤 SSE 대역으로 `complete`를 보낸다. 두 캐시가 무효화됐는지 본다.
  - 수정 전: `AssertionError: expected false to be true` (목록 캐시 `isInvalidated`) → 수정 후 통과
  - jsdom에서는 WASM 엔진이 뜨지 않으니 `useStockfish`를 준비된 상태로 모킹하고, `react-chessboard`는 대역으로 바꿨다.

## 검증
| 단계 | 돌린 것 | 결과 |
|---|---|---|
| 타깃 테스트 | `pnpm test:run src/features/game` | 36개 파일, 388개 통과 |
| 린트 | `pnpm lint` | 오류 0 |
| 실서버 Playwright | 목록 → 미분석 게임 `354165322388865024` 열기 → **게임 분석**(분석 SSE만 `page.route`로 흉내) → 「분석이 저장되었습니다.」 → 화면 안 링크로 목록 복귀 | 복귀할 때 `GET /api/games`를 다시 보냈다(1건 → 2건). 콘솔 오류 0, 그 게임의 `game_analyses`는 0건 그대로(DB 변경 없음) |

## 함께 본 것 (고치지 않음)
- `api/mutations.ts`의 `useSubmitAnalysis`도 상세 캐시만 무효화한다. 그런데 이 훅을 쓰는 화면이 없다(분석 저장은 백엔드가 분석 도중에 한다). 정리할지는 따로 정한다.
- 분석 도중 다른 화면으로 가면 이미 분석이 끊긴다. 화면을 벗어나면 `useBatchAnalysis`의 정리 함수가 EventSource를 닫는다. 그러면 백엔드 `RunGameAnalysisService`가 마지막 구독자가 빠진 것을 보고 엔진 작업을 취소한다. 그래서 따로 손대지 않았다.
