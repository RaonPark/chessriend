---
paths:
  - "frontend/**/*.tsx"
---

# Tailwind CSS / UI Rules

## Core Principles

- NO UI libraries (MUI, shadcn, etc.) — native HTML + Tailwind custom components only
- NO native browser UI: `<select>`, `confirm()`, `alert()` forbidden
  - Why: 네이티브 UI는 체스 테마와 안 어울리고 구식으로 보임
- Dark mode required: all interactive elements need `dark:` variant

## Use Shared Components

| Instead of | Use |
|------------|-----|
| `<select>` | `<Dropdown>` from `@/shared/components/Dropdown` |
| `confirm()` / `alert()` | `<ConfirmDialog>` from `@/shared/components/ConfirmDialog` + `useConfirm()` from `@/shared/hooks/useConfirm` |
| 입력칸이 있는 확인 창 | `<DialogFrame>` from `@/shared/components/DialogFrame` (`<ConfirmDialog>`와 같은 틀) |
| Loading state | `<LoadingSpinner>` from `@/shared/components/LoadingSpinner` |
| Error state | `<ErrorMessage>` from `@/shared/components/ErrorMessage` |
| 앱 아이콘·로고 (`♞` 글자 대신) | `<AppIcon>` from `@/shared/components/AppIcon` |
| Chess piece icon | `<ChessKing>` from `@/shared/components/ChessKing` |
| 우클릭 메뉴 (게임 목록·LNB 등) | `<ContextMenu>` from `@/shared/components/ContextMenu` (항목: 액션 / `separator` / `heading`) |
| 삭제 아이콘 버튼 | `<TrashIcon>` from `@/shared/components/TrashIcon` |
| 선 아이콘 (화살표·폴더·체크 등) | `<Icon name="…">` from `@/shared/components/Icon` (Lucide path — 새 아이콘은 `ICON_PATHS`에 더한다) |
| 켜고 끄기 | `<Switch>` from `@/shared/components/Switch` |
| 버튼 클래스 직접 쓰기 | `BTN_PRIMARY`·`BTN_SECONDARY`·`BTN_DANGER`·`ICON_BTN`·`ICON_BTN_DANGER` from `@/shared/styles/buttonStyles` |
| 왼쪽 메뉴 항목 색 | `NAV_ITEM_ACTIVE`·`NAV_ITEM_IDLE`·`NAV_ITEM_MUTED` from `@/shared/styles/navStyles` |

## Design Tokens & UI Patterns

See `frontend/DESIGN_SYSTEM.md` for full specification:
- Color tokens (`brand` 호두나무·`board-*` 보드 칸·`win`/`loss`/`draw`·다크 면 — `src/index.css` `@theme`)
- Component styles (card, input, form, collapsible)
- Typography scale
- Selection UI patterns (toggle group, pill buttons, card selection)

## Semantic Color Scheme (Quick Reference)

| Role | Color |
|------|-------|
| 면·글자 | stone (다크 면은 `page-dark`·`header-dark`·`surface-dark`) |
| Primary (주 버튼·링크) | `brand` 호두나무 |
| 선택된 메뉴·칩 | `board-light` 배경 + `board-ink` 글자 |
| 승 / 패 / 무 (퍼즐 정답 / 실패) | `win` 세이지 / `loss` 벽돌 / `draw` 회갈색 |
| Analysis (variations) | indigo |
| Saved (saved variations) | emerald |
| Error / Danger | `loss` (아이콘 삭제 버튼은 red) |
| Classification: Brilliant | cyan |
| Classification: Only move (!) | sky |
| Classification: Blunder | red |
| Classification: Mistake | orange |
| Classification: Inaccuracy | yellow |
| Interesting (!?) — 사용자 수동 표시 | fuchsia |

> 분류 기호·색의 단일 출처: `features/game/utils/moveSymbols.ts`(글자색 `className`, 보드 배지·칩 채움색 `badgeClassName` — `MOVE_SYMBOLS`·`INTERESTING_MARK`), 기보 칸 배경색은 `MoveList.tsx`의 `CLASSIFICATION_BG`. 색을 바꿀 때 두 곳과 이 표를 함께 맞춘다.

## Class Order

display → sizing → spacing → border → colors → shadow → transition → dark:
