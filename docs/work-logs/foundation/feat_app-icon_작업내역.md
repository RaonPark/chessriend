# feat/app-icon 작업 내역

## 2026-12-26: 앱 아이콘을 비숍으로

### 무엇을
- 앱 아이콘을 새로 그렸다. 호두나무 타일(`brand` `#7a4a24`) 위에 밝은 칸 색(`board-light` `#f0d9b5`) 비숍.
- 탭 아이콘(`favicon.svg`)이 Vite 기본 아이콘이었고 탭 제목이 `frontend`였다. 새 아이콘과 `Chessriend`로 바꿨다.
- 홈 화면 아이콘(`apple-touch-icon.png`, 180px)을 더했다.
- 머리글 로고와 확인 창 제목 옆의 `♞` 글자를 새 아이콘(`<AppIcon>`)으로 바꿨다.

### 왜
- 사용자 판단: 나이트는 리체스, 폰은 chess.com이 떠오른다. 다른 기물로 Chessriend만의 아이콘을 갖기로 했다.
- 시안(`docs/mockups/app-icon-ui.html`)에 룩·비숍·킹·퀸·킹+하트·두 킹 6개와 배경 4종(호두나무·밝은 칸·다크·보드 칸)을 놓고 사용자가 **B 비숍 + 호두나무**를 골랐다.
- 기물은 직접 그린 도형이다. 리체스·chess.com·Cburnett 기물의 path를 쓰지 않아 `THIRD_PARTY_NOTICES.txt`에 더할 것이 없다.
- 탭 아이콘만 모양이 조금 다르다. 16px에서 시안 그대로는 홈과 목 띠가 뭉개져서, 목 띠를 빼고 기물을 타일에 꽉 채운 판을 따로 그렸다(16·32px로 그려 확대해 비교).
- 홈 화면 아이콘은 모서리를 굴리지 않고 꽉 채웠다. iOS가 모서리를 깎는다.

### 컴포넌트
- `<AppIcon size>` (`shared/components/AppIcon.tsx`): 둥근 타일 + 비숍 SVG. `size` 기본 28. 색은 라이트·다크에서 같다. 장식이라 `aria-hidden`이고, 이름은 옆의 글자(「Chessriend」)가 읽힌다.
  - 머리글: `<AppIcon size={28} />` — 좁은 화면에서는 아이콘만 보인다.
  - 확인 창: `<AppIcon size={22} />`

### 변경 파일
| 파일 | 변경 |
|------|------|
| `docs/mockups/app-icon-ui.html` | 시안 (후보 6개 · 배경 조합 · 놓이는 자리, `#A`~`#F`) |
| `frontend/src/shared/components/AppIcon.tsx` | 새 컴포넌트 |
| `frontend/public/favicon.svg` | Vite 기본 아이콘 → 비숍(작은 크기용) |
| `frontend/public/apple-touch-icon.png` | 새 파일 (180×180) |
| `frontend/index.html` | 탭 제목 `Chessriend`, `apple-touch-icon` 링크 |
| `frontend/src/app/Layout.tsx` | 머리글 로고 `♞` → `<AppIcon>` |
| `frontend/src/shared/components/ConfirmDialog.tsx` | 제목 옆 `♞` → `<AppIcon>` |
| `frontend/DESIGN_SYSTEM.md`, `.claude/rules/ui.md` | 공용 컴포넌트 표에 `<AppIcon>` |

### 검증
- `tsc -b --noEmit`, 바꾼 3개 파일 `eslint` 통과. `src/shared/components`·`src/app` 테스트 6파일 41개 통과.
- 개발 서버(`/patch-notes`)를 헤드리스 크롬으로 캡처해 머리글을 라이트·다크·좁은 화면(420px)에서 확인. `/favicon.svg`·`/apple-touch-icon.png` 200 응답, 탭 제목 `Chessriend`.
- 확인 창(게임 삭제)을 라이트·다크에서 띄워 확인. 프론트 전체 테스트 727개, lint, 빌드 통과.

### 참고
- `apple-touch-icon.png`는 `AppIcon`과 같은 도형을 540px로 그려 180px로 줄인 것이다. 도형을 바꾸면 다시 만들어야 한다.
- `feat/email-login` 작업 중인 작업 폴더에서 만들었다. 로그인 변경분과 겹치는 파일은 없다.
