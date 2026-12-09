# Chessriend — 다음 작업 목록

> 마지막 업데이트: 2026-04-16

---

## 완료된 작업

| # | 작업 | 완료일 |
|---|------|--------|
| 1 | GlobalExceptionHandler | 2026-04-11 |
| 2 | lichess API 에러 처리 | 2026-04-11 |
| 3 | 게임 목록 조회 API (페이지네이션+필터) | 2026-04-11 |
| 4 | 프론트엔드 게임 Import + 목록 + 삭제 | 2026-04-11 |
| 5 | chess.com 게임 가져오기 | 2026-04-11 |
| 6 | ownerUsername + 내 관점 승패 표시 | 2026-04-11 |
| 7 | 체스 테마 UI + 커스텀 컴포넌트 (ConfirmDialog, Dropdown, ChessKing SVG) | 2026-04-11 |
| 8 | 게임 뷰어 (react-chessboard + chess.js + 수 네비게이션) | 2026-04-12 |
| 9 | Stockfish 18 WASM 실시간 평가 + EvalBar | 2026-04-12 |
| 10 | 인터랙티브 분석 (기물 이동 + 변형선 분기/복귀) | 2026-04-12 |
| 11 | Annotation 백엔드 (GameAnnotation 도메인 + DB + CRUD API) | 2026-04-15 |
| 12 | 프론트엔드: 메모 입력 UI + 변형선 저장 | 2026-04-16 |
| 13 | Blunder/Mistake/Inaccuracy 분류 (배치 Stockfish 분석 + MoveList 하이라이트 + 요약) | 2026-04-17 |

---

## 다음 작업

### 1. ~~Blunder/Mistake/Inaccuracy 분류~~ ✅ 완료 (2026-04-17)

### 2. 전체 게임 평가 그래프
- **해야할 것**:
  - 전 수에 대한 Stockfish 평가치 그래프 (lichess 스타일)
  - X축: 수 번호, Y축: centipawn (백 관점)
  - 그래프 클릭 시 해당 수로 이동
  - Blunder/Mistake 지점 마커 표시
- **후보 라이브러리**: recharts 또는 직접 SVG

### 4. Review 도메인 확장
- **해야할 것**:
  - 게임 단위 리뷰 노트 (전체 게임에 대한 소감)
  - 태그/라벨 기능 (예: "오프닝 실수", "엔드게임 연습", "좋은 게임")
  - 리뷰 완료/미완료 상태 관리

### 5. 프론트엔드 추가 기능
- **해야할 것**:
  - 홈페이지 (대시보드: 최근 게임, 통계 요약)
  - 게임 검색 (상대방 이름, 오프닝, 날짜 범위)
  - 반응형 모바일 UI 최적화
  - Vitest + Testing Library 테스트 환경 구축

### 6. 인프라/공통
- **해야할 것**:
  - OpenAPI 문서 (SpringDoc 설정 + 엔드포인트 설명)
  - Move FEN 백엔드 계산 (현재 프론트에서 chess.js로 처리 중, 필요 시 백엔드 전환)
  - 사용자 인증 시스템 (추후 계정 연결 시 필요)

### 7. 디스커버드 어택 판정 나누기 (2026-12-09 추가)
- **해야 할 것**:
  - 지금은 디스커버드 체크도 디스커버드 어택으로 판정해서, 체크하는 퍼즐에 두 테마가 함께 붙는다
  - 비키면서 기물을 공격하면 디스커버드 어택, 체크하면 디스커버드 체크만 붙게 고친다
  - 이미 만든 퍼즐의 테마를 다시 매긴다. 저장된 데이터가 바뀌므로 패치 노트 「주요 변경 사항」에 쓴다
- **고칠 곳**: `game/adapter/out/chess/ChesslibPuzzleThemeTagger.kt`와 테스트, `docs/puzzle-themes.md`

### 8. 화면 문구 정리 (2026-12-09 추가)
- **해야 할 것**:
  - 해요체로 남은 화면 문구를 합니다체로 바꾼다(`.claude/rules/ui-text.md`). 대상 파일은 `docs/patch-notes/GLOSSARY.md` 5절에 있다. 그 문구로 요소를 찾는 테스트도 함께 고친다
  - 수 분류 영어 라벨(Brilliant, Only move, Blunder, Mistake, Inaccuracy)을 한국어로 바꿀지 정한다
  - 게임·경기·대국이 섞인 표기(**가져올 경기 수**, **경기 정보**, 「대국 날짜」)를 하나로 맞출지 정한다
- **먼저**: `cd frontend && pnpm install`. `node_modules`가 없으면 eslint·tsc 훅이 검사를 건너뛴다

---

## 권장 작업 순서

1. ~~Blunder/Mistake 분류~~ ✅
2. **전체 게임 평가 그래프** — Blunder 분류 데이터를 시각화
3. **Review 확장 (노트, 태그)** — 리뷰 경험 강화
4. **홈/검색/모바일** — 사용성 개선
5. **인프라 (OpenAPI, 인증)** — 배포 준비
