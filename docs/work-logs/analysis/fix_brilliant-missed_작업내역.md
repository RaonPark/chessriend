# 탁월수 누락: 나이트를 주고 폰 두 개를 받는 희생

> **이후 변경 (fix/brilliant-promotion)**: 아래의 "승격이면 승격한 기물"은 당시 기록이다. 지금은 승격이면 내준 기물을 폰으로 보고, 승격으로 오른 가치도 순손실에서 뺀다. [`fix_brilliant-promotion_작업내역.md`](fix_brilliant-promotion_작업내역.md) 참고.

## 증상
- **어디서**: 복기 화면 `/games/353787836966633472`
- **무엇을 하면**: 서버 분석(depth 18)을 마친 뒤 기보를 본다.
- **기대**: `18.Nxg5`에 `!!`(탁월수)가 붙는다. chess.com에서도 탁월수로 나왔다.
- **실제**: 분류가 없다. 평가는 +4.40 → +4.30(cp 손실 10)이라 승률 조건은 통과하는데, 희생으로 보지 않았다.

## 원인
- `ChesslibAdapter.analyzeMove`가 `순손실 ≥ SACRIFICE_MIN_LOSS(2)`일 때만 희생(`isAtRisk`)으로 봤다.
- `18.Nxg5`의 g5 교환은 `Nxg5 hxg5 Bxg5`다. 백은 나이트 3을 잃고 폰 두 개(1+1)를 얻어 **순손실이 1**이다.
- 기준 2는 폰 희생(갬빗)을 빼려고 정한 값이었다(`fix_brilliant-legal-see`). 그런데 같은 순손실 1인 "나이트를 주고 폰 두 개"도 함께 빠졌다.

## 수정
### 판정 기준
- 기물 희생이면 아래 중 하나에 해당한다.
  - 순손실 ≥ 2 (기존 그대로)
  - **폰이 아닌 기물이고, 순손실 ≥ 1이고, 그 기물을 처음 잡는 상대 기물이 더 싸다** (새 조건)
- "더 싼 기물에게 잡힌다"는 체스에서 말하는 "기물을 내준다"와 같다. 같은 값 기물에게 잡히면 교환이다.

### 단순히 1로 내리지 않은 이유
순손실 1 안에는 성격이 다른 두 가지가 섞여 있다.

| | 교환 수순 | 처음 잡는 상대 기물 | 성격 |
|---|---|---|---|
| `18.Nxg5` | Nxg5 **h**xg5 Bxg5 | 폰 (나이트보다 쌈) | 나이트를 폰과 바꿈 → 기물 희생 |
| `6.Nd5` | Nd5 **N**xd5 exd5 Qxd5 | 나이트 (같은 값) | 나이트끼리 바꾼 뒤 폰을 잃음 → 폰 손실 |

처음 잡는 기물을 보면 둘을 가를 수 있다.

### 코드
- `domain/analysis/MoveClassifier.kt`
  - 상수 `PIECE_SACRIFICE_MIN_LOSS = 1`을 추가했다. `SACRIFICE_MIN_LOSS = 2`는 그대로 둔다.
  - 판정 함수 `isSacrifice(piece, netLoss, firstCapturer)`를 추가했다. 규칙은 도메인에 두고, 어댑터는 값만 계산해서 넘긴다.
- `adapter/out/chess/ChesslibAdapter.kt`
  - `cheapestCapture(board, square)`를 추가했다. 차례인 쪽이 그 칸을 잡는 합법 수 중 가장 싼 기물의 수를 준다. 승격 포획은 퀸 승격만 본다.
  - `exchangeGain`은 이 함수로 첫 포획을 고르도록 바꿨다. 동작은 같다.
  - `analyzeMove`는 처음 잡는 상대 기물을 구해 `isSacrifice`로 `isAtRisk`를 정한다. 기물은 수를 둔 뒤 그 칸에 선 기물이다(승격이면 승격한 기물).
  - chesslib `Move`는 도메인 `Move`와 이름이 겹쳐 `ChesslibMove`로 import했다.
- `domain/analysis/PieceKind.kt`: `MoveContext.isAtRisk` 설명을 "희생인지 (`isSacrifice`)"로 바꿨다.
- 문서: `docs/guide.md` "희생 판정 (탁월수)", `game/domain/README.md`, `game/adapter/README.md`

### 계약
- API 응답 모양, DB 스키마, 분류 값(`brilliant`)은 바뀌지 않았다.

## 사용자와 정한 기준
- **권장안**(처음 잡는 기물이 더 쌀 때만 순손실 1부터)으로 간다.
- **이미 크게 이기는 장면도 제외하지 않는다.** `18.Nxg5`는 +4.40에서 둔 수인데 chess.com도 탁월수로 표시했다.
- **되찾는 희생도 탁월수다.** 예를 들어 룩으로 폰을 잡고 다음 수에 비숍으로 되찾는 수. 그래서 엔진 수순으로 "되찾는지"를 따지지 않고 그 칸의 교환만 본다(기존 방침 유지).
- 저장된 분석은 **이 게임만** 다시 분석한다.

## 부작용 측정
DB의 게임 131개(7,489수)에서 판정 코드(`exchangeGain`, `GameAnalyzer`)를 그대로 불러 측정했다. DB에는 쓰지 않았다. 측정용 임시 테스트(`SeeAuditTmpTest.kt`)는 끝나고 지웠다.

- 기존 기준(순손실 ≥ 2)에서는 빠지고 "폰 아닌 기물, 순손실 ≥ 1"에서 희생이 되는 수가 31수 있었다.
- 그 31수에 엔진 평가(depth 18)를 붙여 탁월수 조건까지 봤다. 분석된 15게임은 저장된 평가를, 나머지는 해당 수만 Stockfish로 평가했다.

| 수 | 교환 | 단순히 1로 내림 | 권장안 |
|---|---|---|---|
| `18.Nxg5` (이 게임) | N ↔ 폰 2 | !! | **!!** |
| `17.Nxc6+` | N ↔ 폰 2 | !! | !! |
| `12...Bxd4` | B ↔ 폰 2 | !! | !! |
| `20.Bxe6+` | B ↔ 폰 2 | !! | !! |
| `22...Rdxe3+` | R ↔ N + 폰 | !! | !! |
| `20.Rxe5+` | R ↔ N + 폰 | !! | !! |
| `34...Rxh2` | R ↔ N + 폰 | !! | !! |
| `6.Nd5` | N 교환 + 폰 손실 | !! ✗ | 빠짐 |
| `5.Nd5` | N 교환 + 폰 손실 | !! ✗ | 빠짐 |
| `27...Ne4` | N↔B 교환 + 폰 손실 | !! ✗ | 빠짐 |

- 권장안은 오판 3개만 빼고 진짜 희생 7개를 남긴다.
- 수정한 코드로 다시 확인했다.
  - 기존 기준에서 희생이던 186수 중 빠진 수: 0
  - 새로 희생이 된 수: 16 (측정 목록과 일치)
  - 분석된 15게임에서 새로 `!!`가 되는 수는 `18.Nxg5` 하나다. 사라지는 `!!`는 없다.
- 표의 나머지 6개는 아직 분석하지 않은 게임에 있어, 그 게임을 분석할 때 `!!`가 붙는다.

## 테스트
### 재현 테스트 (고치기 전 실패 → 고친 뒤 통과)
- `ChesslibAdapterTest` — `Nxg5 : 나이트를 주고 폰 두 개(hxg5 Bxg5, 순손실 1)를 받는 것도 기물 희생 → isAtRisk`
  - 이 게임의 수순을 `reconstructFens`로 재생해 18수 직전 포지션을 만든다.
  - 수정 전: `org.opentest4j.AssertionFailedError: expected:<true> but was:<false>`

### 엣지 케이스
- `ChesslibAdapterTest`
  - `Rdxe3+ : 룩을 주고 나이트+폰(fxe3 Rxe3, 순손실 1) — 폰에게 잡히는 익스체인지 희생 → isAtRisk` (실제 게임 포지션)
  - `Nd5 : 나이트끼리 교환한 뒤 폰을 잃음(Nxd5 exd5 Qxd5, 순손실 1)은 기물 희생 아님 → isAtRisk=false` (측정에서 오판이던 실제 포지션)
  - `f7+ : 킹만 잡을 수 있는 폰 전진(순손실 1)도 폰 희생이라 isAtRisk=false`
- `MoveClassifierTest` `isSacrifice`
  - 순손실 ≥ 2면 누가 잡든 희생
  - 순손실 1이라도 더 싼 기물에게 잡히면 희생 (N/폰, B/킹, R/나이트, Q/룩)
  - 순손실 1인데 같은 값 기물에게 잡히면 아님 (N/N, N/B, R/R)
  - 폰은 희생 아님 (폰/킹, 폰/폰)
  - 순손실 0 이하이거나 잡는 기물이 없으면 아님

### 검증 (`/verify`)
- 타깃 테스트 7개 클래스, 82개 통과, 실패 0
  - `ChesslibAdapterTest` 30, `MoveClassifierTest` 19, `GameAnalyzerTest` 7, `RunGameAnalysisServiceTest` 2, `GeneratePuzzlesServiceTest` 12, `LichessOpeningBookTest` 6, `OpeningClassifierTest` 6
- `RealEngineAnalysisTest`(`RUN_ENGINE_TEST=1`, depth 18) 통과
  - 탁월수는 여전히 `11.Bxf7+` 하나다.
  - 분포 `{null=27, inaccuracy=4, only=3, brilliant=1, mistake=4}`. 이전 기록보다 mistake가 하나 많다. 엔진 결과가 실행마다 조금씩 달라서 생기는 차이로 보이며, 희생 판정과는 관계없다(탁월수 개수는 같다).
- 이 게임 재분석(`GET /api/games/353787836966633472/analysis/run`, depth 18)
  - 재분석 전 분석을 백업했다(세션 임시 폴더, 보관하지 않음).
  - 바뀐 수는 `18.Nxg5`(moveIndex 34) 하나다: 분류 없음 → `brilliant`. 평가값(+4.40 → +4.30)과 나머지 42수의 분류는 같다.
- 실서버 Playwright: `/games/353787836966633472`에서 `18. Nxg5 !!`가 보이고, 백 요약에 `!! 1`이 보인다. 콘솔 에러·경고 0, 4xx/5xx 0.
  - 스크린샷 `docs/test-screenshots/fix-brilliant-missed_18-Nxg5.png` (gitignore 대상)

## 주의 / 후속
- 다른 분석된 게임은 다시 분석하지 않았다. 측정상 분석된 15게임 중 판정이 바뀌는 수는 이 게임의 `18.Nxg5`뿐이라 따로 할 일은 없다.
- 크게 이기는 장면의 희생을 뺄지는 정하지 않았다. 남은 7개 중 6개가 +4.4 이상에서 둔 수다(`34...Rxh2`는 이미 4수 메이트). chess.com 결과를 보며 필요하면 따로 정한다.
- 이동한 기물의 칸만 보는 한계는 그대로다(`fix_brilliant-legal-see`의 "주의").
