# 오프닝 표 (`a.tsv` ~ `e.tsv`)

게임의 오프닝 이름을 정하는 표다. `LichessOpeningBook`(`game/adapter/out/chess/`)이 읽는다.

## 출처와 라이선스

- [lichess-org/chess-openings](https://github.com/lichess-org/chess-openings)의 `a.tsv` ~ `e.tsv`를 그대로 복사했다
- 가져온 시점: 커밋 `48a8c0e` (2026-11-20). 5개 파일 3,865줄(머리줄 제외)
- 라이선스: **CC0 1.0** (퍼블릭 도메인). 원 저장소 README: "As a collection of facts, this data set is in the public domain". 출처 표기 의무는 없지만 `NOTICE`와 `frontend/public/THIRD_PARTY_NOTICES.txt`에 적어 두었다

## 형식

탭으로 나눈 3열, 첫 줄은 머리줄이다.

| 열 | 예 | 쓰임 |
|---|---|---|
| `eco` | `C55` | `Opening.eco` |
| `name` | `Italian Game: Two Knights Defense` | `Opening.name`. `"패밀리: 변화, 하위 변화"` 꼴이라 `:` 앞이 패밀리, `:` 뒤 첫 `,`까지가 변화 |
| `pgn` | `1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6` | 이 수순의 마지막 포지션에 위 이름이 붙는다 |

- 서버는 첫 조회 때 각 줄의 수순을 chesslib로 재생해 "마지막 포지션 → 이름" 맵을 만든다. 포지션 키는 FEN 앞 3필드(기물 배치·차례·캐슬링)다
- 같은 포지션이 두 줄에 나오면 먼저 나온 줄을 쓴다(2026-11-20 표에는 1건)
- 게임은 수를 처음부터 재생해 표에 있는 가장 깊은 포지션의 이름을 받는다. 수순이 달라도 같은 포지션에 닿으면 같은 이름이다

## 표를 새로 받을 때

1. 원 저장소의 `a.tsv` ~ `e.tsv`를 이 폴더에 덮어쓴다. 다른 파일(`dist/` 등)은 쓰지 않는다
2. 위 "가져온 시점"의 커밋·날짜·줄 수를 고친다
3. `./gradlew test --tests "org.raonpark.chessriend.game.adapter.out.chess.LichessOpeningBookTest" --tests "org.raonpark.chessriend.game.application.OpeningClassifierTest"` — 이름이 바뀌어 실패하면 기대값을 새 이름으로 고친다
4. 서버를 다시 띄우면 `OpeningReclassificationWorker`가 저장된 게임 이름을 새 표로 맞춘다(로그 `opening reclassification done: scanned=… changed=…`)
