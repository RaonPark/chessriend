# Architecture Overview

## Backend: Hexagonal Architecture

### 왜 Hexagonal인가?

체스 리뷰 앱은 외부 의존성이 많다:
- chess.com API, lichess API (게임 가져오기)
- Stockfish 엔진 (분석)
- PostgreSQL (저장)
- 프론트엔드 REST API (입력/출력)

Hexagonal Architecture를 사용하면 이 외부 의존성들을 **인터페이스(Port)** 뒤에 숨길 수 있다.
도메인 로직은 "lichess에서 가져오는지 chess.com에서 가져오는지" 모른다.
새 체스 사이트가 추가되어도 Adapter만 하나 더 만들면 된다.

### 레이어 규칙

```
Domain ← Port ← Adapter
(안쪽)          (바깥쪽)
```

- **의존성 방향은 항상 안쪽으로.** Adapter → Port → Domain 순으로 의존.
- Domain은 Spring, DB, HTTP 등 외부 프레임워크를 절대 import하지 않는다.
- Port는 인터페이스만 정의한다.
- Adapter가 Port를 구현하고, Spring Bean으로 등록한다.

### 각 도메인 모듈 구조

```
game/
├── domain/              # 순수 Kotlin 클래스. 외부 의존성 zero.
│   ├── Game.kt          # 엔티티
│   ├── Move.kt          # 값 객체
│   └── Position.kt      # 값 객체 (FEN 기반)
│
├── application/         # UseCase 구현 (domain + port 사용)
│   └── ImportGameUseCase.kt
│
├── port/
│   ├── in/              # Inbound Port - UseCase 인터페이스
│   │   └── ImportGamePort.kt
│   └── out/             # Outbound Port - 외부 시스템 인터페이스
│       ├── GameRepository.kt
│       └── ChessGameClient.kt
│
└── adapter/
    ├── in/web/          # Inbound Adapter - REST Controller
    │   └── GameController.kt
    └── out/
        ├── persistence/ # Outbound Adapter - DB 구현
        │   └── R2dbcGameRepository.kt
        └── client/      # Outbound Adapter - 외부 API 구현
            ├── LichessClient.kt
            └── ChessComClient.kt
```

### 흐름 예시: "lichess에서 게임 가져오기"

```
GET /api/games/import?source=LICHESS&username=magnus

1. [GameController]       ← SSE (text/event-stream) 연결
2. [ImportGameService]    → ChessGameClient.fetchGames(criteria)
3. [LichessClient]        → lichess NDJSON API 호출 (application/x-ndjson)
4.                        ← 게임 1개씩 스트리밍 수신
5. [ImportGameService]    → existsBySourceGameId() 중복 체크
6.                        → save() DB 저장
7. [GameController]       → GameResponse 변환, SSE로 클라이언트에 전달
8.                        (4~7 반복, 게임마다 실시간 전달)
```

### 흐름 예시: "분석 후 전술 퍼즐 생성" (백그라운드)

```
분석 저장 (RunGameAnalysisService / SaveGameAnalysisService)
  → SchedulePuzzleGenerationUseCase.schedule(gameId)     ← 즉시 반환 (분석 응답은 기다리지 않음)

[PuzzleGenerationWorker]   Channel 큐 → 단일 코루틴이 게임을 하나씩 처리
  └ 서버 시작 시(ApplicationReadyEvent) 생성 표시 없는 분석 게임 백필
[GeneratePuzzlesService]
  1. 상대 mistake/blunder 직후 내 차례 포지션 → ChessEngine.evaluate (MultiPV 2)
  2. PuzzleRules.canStart (내 승률 ≥ 70% + 유일수/1수 메이트) → 유일수가 이어지는 동안 라인 연장
  3. PuzzleThemeTagger.tag (보드 기하로 테마 판정) + 추크츠방(널 무브를 엔진으로 비교)
  4. PuzzleRepository.replaceForGame (게임 퍼즐 교체 + 생성 완료 표시, 같은 수의 퍼즐은 ID 유지)

(헤더 X-Visitor-Id: 브라우저 익명 방문자 UUID)
GET  /api/puzzles/random?theme=FORK&exclude=12   → 이 방문자가 안 푼 무작위 퍼즐 (테마 필터 — 현재 화면에선 안 씀, 직전 퍼즐 회피)
GET  /api/puzzles/random?includeSolved=true      → 푼 퍼즐도 포함 (다 풀고 "다시 풀기")
GET  /api/puzzles/themes                          → 테마별 전체/안 푼 퍼즐 수 (현재 화면에선 안 씀)
POST /api/puzzles/{id}/attempts                   → 결과 기록 (SOLVED/FAILED/REVEALED, 첫 결과만)
```

- 퍼즐은 게임에 종속된다(`puzzles.game_id` FK `ON DELETE CASCADE`). 별도 애그리게이트가 아니라 `game/domain/puzzle/` 하위 패키지로 둔다.
- 전술 테마는 엔진이 알려주지 않으므로 체스 규칙 어댑터(`ChesslibPuzzleThemeTagger`, 리체스 lichess-puzzler 규칙 이식)가 판정한다. 도메인은 테마 enum(`PuzzleTheme`)만 안다.
- **풀이 기록(`puzzle_attempts`)은 방문자 단위**다. 아직 로그인이 없어서 프론트가 localStorage 에 만든 UUID(`VisitorId`)를 헤더로 보낸다. 인증이 아니라 "이 브라우저가 푼 퍼즐"을 구분하는 표식일 뿐이라, 브라우저 데이터를 지우면 처음부터 다시 나온다. 로그인이 생기면 이 ID 를 사용자에 묶으면 된다.
  - 결과는 정해지는 순간(첫 오답 = FAILED) 한 번만 기록한다(PK `visitor_id, puzzle_id` + `ON CONFLICT DO NOTHING`). 그래서 틀린 뒤 건너뛰어도 다시 나오지 않는다.
  - 재분석으로 퍼즐을 다시 만들어도 같은 수(`game_id, move_index`)의 퍼즐은 UPSERT 로 ID 를 유지해 기록이 사라지지 않는다. 퍼즐이 지워지면 기록도 CASCADE 로 지워진다.

### SSE (Server-Sent Events) 스트리밍

게임 import는 **end-to-end 스트리밍** 구조:

```
lichess API          Backend                    Frontend
    │                    │                          │
    │──NDJSON 게임1──→  │                          │
    │                    │──중복체크──→ DB           │
    │                    │──save────→ DB            │
    │                    │──SSE event──────────→    │  ← 게임1 표시
    │──NDJSON 게임2──→  │                          │
    │                    │──중복체크──→ DB           │
    │                    │──(중복 skip)             │
    │──NDJSON 게임3──→  │                          │
    │                    │──save────→ DB            │
    │                    │──SSE event──────────→    │  ← 게임3 표시
    │                    │                          │
```

**왜 SSE인가:**
- WebFlux의 `Flow<T>` + `text/event-stream`으로 별도 라이브러리 없이 지원
- lichess NDJSON 스트리밍을 끊지 않고 클라이언트까지 전달
- 수백 게임 import 시 전체 완료 대기 없이 실시간 진행 표시 가능
- 서버→클라이언트 단방향 스트리밍에 적합 (GraphQL Subscription은 과도함)

**프론트엔드 연동 (추후):**
```typescript
const eventSource = new EventSource(
  '/api/games/import?source=LICHESS&username=magnus'
);
eventSource.onmessage = (event) => {
  const game = JSON.parse(event.data);
  // 게임 목록에 추가, 진행률 업데이트
};
eventSource.onerror = () => eventSource.close();
```

**curl 테스트:**
```bash
curl -N "http://localhost:8081/api/games/import?source=LICHESS&username=magnus&max=5"
```

## Frontend: Feature-based Structure

### 구조

```
frontend/src/
├── app/                # 앱 셸 (providers, router, Layout)
├── features/           # 기능 단위 폴더
│   ├── game/           # 게임 목록·가져오기·복기(보드·기보·분석·메모)·폴더
│   ├── puzzle/         # 전술 퍼즐 (내 게임에서 상대가 실수한 순간 풀기 — 보드 + 패널)
│   └── settings/       # 브라우저별 사용자 설정 (헤더 다이얼로그, localStorage — 테마·엔진 최선수 화살표)
├── shared/             # 공유 코드
│   ├── api/            # API 클라이언트 (apiFetch, ApiError)
│   ├── components/     # Dropdown, ConfirmDialog, ContextMenu 등 공통 UI
│   ├── hooks/          # useConfirm
│   └── types/          # PagedResponse 등 공용 타입
├── test/               # vitest setup, MSW 핸들러
├── App.tsx
└── main.tsx

> 처음 계획했던 `analysis/`, `review/` feature는 따로 두지 않고 `game/` 안에 합쳤다(분석·복기 모두 게임 상세 화면의 일부). 자세한 구조는 [`frontend/README.md`](../frontend/README.md).
```

### 핵심 라이브러리

| 라이브러리 | 역할 | 설명 |
|-----------|------|------|
| **chess.js** | 체스 로직 | 수 이동 검증, FEN/PGN 파싱, 체크/체크메이트 판정 |
| **react-chessboard** | 보드 UI | 드래그앤드롭, 화살표, 하이라이트 지원 체스보드 컴포넌트 |

### chess.js 기본 사용법

```typescript
import { Chess } from 'chess.js'

// 새 게임 생성
const game = new Chess()

// PGN에서 게임 로드
game.loadPgn('1. e4 e5 2. Nf3 Nc6 3. Bb5 a6')

// 현재 보드 상태 (FEN)
game.fen() // → 'r1bqkbnr/1ppp1ppp/p1n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 0 4'

// 수 이동
game.move('d4')
game.move({ from: 'e7', to: 'e5' })

// 기보 탐색 (undo/redo)
game.undo()

// 가능한 수 목록
game.moves() // → ['a3', 'b3', 'c3', ...]
```

### react-chessboard 기본 사용법

```tsx
import { Chessboard } from 'react-chessboard'
import { Chess } from 'chess.js'

function ReviewBoard() {
  const [game, setGame] = useState(new Chess())

  function onPieceDrop(source: string, target: string) {
    const move = game.move({ from: source, to: target })
    if (move === null) return false // 불법 수
    setGame(new Chess(game.fen()))
    return true
  }

  return (
    <Chessboard
      position={game.fen()}
      onPieceDrop={onPieceDrop}
      boardWidth={560}
    />
  )
}
```
