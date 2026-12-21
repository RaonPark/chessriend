# Chessriend

[![CI](https://github.com/RaonPark/chessriend/actions/workflows/ci.yml/badge.svg)](https://github.com/RaonPark/chessriend/actions/workflows/ci.yml)

Chessriend는 Lichess와 Chess.com에서 둔 내 체스 게임을 가져와 Stockfish로 분석하고, 수마다 메모와 화살표를 남기며 복기하는 웹 앱입니다.
엔진 점수를 보는 데서 끝내지 않고, 내가 둔 게임을 내 말로 정리해 두려고 만들었습니다.

![복기 화면](docs/images/guide/06-review.png)

## 기능

- Lichess·Chess.com 닉네임으로 게임 가져오기, PGN 붙여 넣기
- 폴더와 오프닝별 묶음(오프닝 전적·cp loss 평균), 결과·시간·분석 여부·플랫폼·상대 레이팅 필터로 게임 정리
- Stockfish 분석: 수 분류(`!!` `!` `??` `?` `?!`)와 평균 cp loss
- 수별 메모·화살표·변형선, 게임 애칭과 메모
- 분석한 게임에서 상대가 실수한 장면으로 만든 전술 퍼즐 — 테마별로 골라 풀고, 실전에서 둔 수와 비교
- 앱 안에서 버전별 패치 노트 보기

화면별 사용법은 [사용 가이드](docs/guide.md)에 있습니다.

## 시작하기

Docker, JDK 25, pnpm 10, Stockfish가 필요합니다.

```bash
docker compose up -d postgres                              # PostgreSQL
./gradlew flywayMigrate generateJooq && ./gradlew bootRun  # 백엔드, http://localhost:8081
cd frontend && pnpm install && pnpm dev                    # 프론트엔드, http://localhost:5173
```

백엔드와 프론트엔드는 터미널을 나눠 띄우고, 브라우저에서 http://localhost:5173 을 엽니다.

Stockfish는 macOS Homebrew 경로(`/opt/homebrew/bin/stockfish`)에서 찾습니다. 다른 곳에 설치했다면 `.env`에 `CHESS_ENGINE_PATH`를 적습니다. 그 밖의 설정과 테스트 방법은 [src/README.md](src/README.md)에 있습니다.

## 문서

- [사용 가이드](docs/guide.md): 화면별 사용법, 수 분류 기준, 체스 용어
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
