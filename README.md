# Chessriend

[![CI](https://github.com/RaonPark/chessriend/actions/workflows/ci.yml/badge.svg)](https://github.com/RaonPark/chessriend/actions/workflows/ci.yml)

Chessriend는 Lichess와 Chess.com에서 둔 내 체스 게임을 가져와 Stockfish로 분석하고, 수마다 메모와 화살표를 남기며 복기하는 웹 앱입니다. 실전에서 놓친 전술은 퍼즐로 다시 풀어 볼 수 있습니다.
엔진 점수를 보는 데서 끝내지 않고, 내가 둔 게임을 내 말로 정리해 두려고 만들었습니다.

![복기 화면 — 수별 메모와 화살표, 파란 화살표는 엔진 최선수](docs/images/guide/08-review.png)

## 기능

구글 계정이나 이메일로 로그인한 뒤, 게임을 가져와서 퍼즐을 풀기까지 이런 순서로 씁니다.

1. **가져오기**: Lichess·Chess.com 닉네임으로 내 게임을 가져오거나 PGN을 붙여 넣습니다. 기간을 고르지 않으면 최신 게임부터 받고, 이미 있는 게임은 건너뜁니다.
2. **게임 목록**: 게임마다 끝난 장면과 결과, 내 cp loss, 블런더·실수 개수가 보입니다. 결과·시간·분석 여부·플랫폼·상대 레이팅으로 거르고, 폴더·오프닝별 묶음(오프닝 전적·cp loss 평균)·게임 이름으로 정리합니다.
3. **분석**: Stockfish(깊이 18)가 모든 수를 평가해 탁월수 `!!`·유일수 `!`·블런더 `??`·실수 `?`·부정확한 수 `?!`를 붙이고, 평균 cp loss와 평가 그래프를 보여 줍니다.
4. **복기**: 내가 둔 수마다 메모·화살표·`!?`(흥미로운 수)를 남기고, 보드의 수 피드백·엔진 최선수 화살표·실시간 평가·변형선으로 "이렇게 뒀다면?"을 확인합니다. 게임 전체 메모도 남길 수 있습니다.
5. **전술 퍼즐**: 분석한 게임에서 상대가 실수한 직후의 내 차례 장면이 퍼즐로 나옵니다. 실전에서 놓친 전술을 테마별로 골라 풀고, 실전에서 둔 수와 정답을 비교합니다. **내 실수** 탭에서는 내가 실수하기 직전 장면에서 엔진 최선수를 찾습니다.

그 밖에 앱 안에서 버전별 패치 노트를 보고, 라이트·다크 테마를 고를 수 있습니다.

| 게임 목록 | 전술 퍼즐 |
|---|---|
| ![게임 목록](docs/images/guide/03-game-list.png) | ![전술 퍼즐 결과 — 실전에서 둔 수와 정답 비교](docs/images/guide/12-puzzle-result.png) |

단계별 사용법과 복기 순서는 [사용 가이드](docs/guide.md)에 있습니다.

## 시작하기

Docker, JDK 25, pnpm 10, Stockfish가 필요합니다.

```bash
docker compose up -d postgres                              # PostgreSQL
./gradlew flywayMigrate generateJooq && ./gradlew bootRun  # 백엔드, http://localhost:8081
cd frontend && pnpm install && pnpm dev                    # 프론트엔드, http://localhost:5173
```

백엔드와 프론트엔드는 터미널을 나눠 띄우고, 브라우저에서 http://localhost:5173 을 엽니다.

Stockfish는 macOS Homebrew 경로(`/opt/homebrew/bin/stockfish`)에서 찾습니다. 다른 곳에 설치했다면 `.env`에 `CHESS_ENGINE_PATH`를 적습니다. 로그인하려면 `.env`에 구글 키([만드는 법](src/README.md#구글-로그인-키-만들기))나 메일 계정([만드는 법](src/README.md#인증-메일-보내기))이 있어야 합니다. 그 밖의 설정과 테스트 방법은 [src/README.md](src/README.md)에 있습니다.

## 문서

- [사용 가이드](docs/guide.md): 가져오기부터 전술 퍼즐까지 단계별 사용법, 복기 순서, 수 분류 기준, 체스 용어
- [src/README.md](src/README.md): 백엔드 구조, 실행·빌드·테스트, 환경 변수, REST API
- [frontend/README.md](frontend/README.md): 프론트엔드 구조
- [docs/architecture.md](docs/architecture.md): 설계 배경
- [docs/patch-notes/](docs/patch-notes/): 패치 노트
- [docs/work-logs/](docs/work-logs/): 작업 내역

## 개발

이 저장소는 Claude Code로 개발합니다. 프로젝트 규칙은 [CLAUDE.md](CLAUDE.md)와 [.claude/](.claude/)에 있고, 새 기능은 `/feature-flow`로, 버그 수정은 `/bugfix`로 시작합니다. 단계별로 무엇을 하는지는 [docs/dev-workflow.md](docs/dev-workflow.md)에 있습니다.

PR을 올리면 CI가 백엔드 테스트와 프론트엔드 테스트·빌드를 돌립니다.

## 서드파티 고지

체스 기물 그림(Cburnett)은 BSD 3-Clause 라이선스로 씁니다. 전체 고지는 [NOTICE](NOTICE)와 [frontend/public/THIRD_PARTY_NOTICES.txt](frontend/public/THIRD_PARTY_NOTICES.txt)에 있습니다.
