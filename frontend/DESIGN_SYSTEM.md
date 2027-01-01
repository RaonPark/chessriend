# Chessriend Design System

> UI 컴포넌트와 디자인 토큰의 통일성을 위한 가이드
>
> 2026-12 개편(`feat/ui-redesign`) 기준이다. 시안은 `docs/mockups/home-ui.html`(② 빈티지 플랫), `docs/mockups/redesign-pages-ui.html`(퍼즐 C안·가져오기·패치 노트), `docs/mockups/review-ui.html`(복기 화면 A안).

---

## 디자인 철학

- **나무 보드 + 돌 회색**: 면과 글자는 Tailwind `stone`, 강조는 보드 칸 색과 호두나무 갈색(`brand`). 원색을 쓰지 않는다
- **글자보다 그림**: 결과는 보드 위 원(승·패·무), 시간 분류는 아이콘, 플랫폼은 로고로 보인다. 숫자는 분석한 게임에만 적는다(블런더 0개도 적는다)
- **네이티브 UI 금지**: `<select>`, `confirm()`, `alert()`를 쓰지 않는다
- **다크 모드 기본 지원**: 모든 요소에 `dark:` 짝을 둔다. 다크는 자동 반전이 아니라 `-dark` 토큰을 따로 고른다
- **라운딩**: 패널 `rounded-lg`, 버튼·입력 `rounded-md`, 칩·뱃지 `rounded-full`, 다이얼로그 `rounded-xl`

---

## 색상 토큰 (`src/index.css` `@theme`)

이름 끝 `-dark`는 다크 모드 짝이다: `text-brand dark:text-brand-dark`.

| 토큰 | 라이트 | 다크(`-dark`) | 쓰는 곳 |
|---|---|---|---|
| `brand` | `#7a4a24` | `#d9a877` | 주 버튼, 링크 글자, 스위치 켜짐 |
| `brand-hover` | `#643b1b` | `#e6bb8f` | 주 버튼 호버 |
| `board-light` | `#f0d9b5` | — | 선택된 메뉴·칩 배경(`/60`·`/35`) |
| `board-dark` | `#b58863` | — | 다크 선택 배경(`/25`), 패치 노트 표식 |
| `board-ink` | `#5b3517` | — | 선택된 메뉴 글자 |
| `win` | `#487261` | `#86b39d` | 승, 정답, 진행률, 완료 체크 |
| `loss` | `#ae5142` | `#e38d7b` | 패, 실패, 오류, 중단 버튼 |
| `draw` | `#77716a` | `#a8a29e` | 무 |
| `brilliant` | `#1d8088` | `#6cc5cb` | 탁월수 `!!` |
| `only` | `#3d6da6` | `#8db5e3` | 유일수 `!` |
| `blunder` | `#af4536` | `#ed9881` | 블런더 `??` |
| `mistake` | `#a56b1c` | `#dbb272` | 실수 `?` |
| `inaccuracy` | `#807919` | `#dccb6a` | 부정확한 수 `?!` |
| `interesting` | `#8d4a86` | `#d59bd0` | 흥미로운 수 `!?` (사용자가 붙이는 표시) |
| `mark-paper` | `#fff8ea` | — | 수 분류 딱지·보드 배지 바탕 |
| `mode` | `#8b6440` | `#c9a27a` | 시간 분류 아이콘 |

| 다크 면 | 값 | 쓰는 곳 |
|---|---|---|
| `page-dark` | `#1b1917` | 페이지 배경, 주 버튼 글자(다크) |
| `header-dark` | `#211f1d` | 상단 메뉴 |
| `surface-dark` | `#232120` | 패널·다이얼로그 |

라이트 면은 Tailwind 기본: 페이지 `bg-stone-100`, 패널 `bg-white` + `ring-1 ring-stone-200`, 구분선 `border-stone-200`(다크 `stone-800`).

### 의미 색 (바뀌지 않은 것)

| 역할 | 색 |
|---|---|
| 분석·내가 둔 변형선 (퍼즐 분석의 "내 수" 포함) | indigo |
| 저장된 변형선 | emerald |
| 방금 둔 수의 출발·도착 칸 | amber 35% 겹침 (`GameBoard.tsx` `LAST_MOVE_STYLE`) |
| 체크당한 킹 | 킹 뒤에서 번지는 빨강 (`utils/check.ts` `CHECK_STYLE`). 벽돌색(`loss`)은 어두운 칸에 묻혀 쓰지 않는다 |

### 수 분류 표시

기호·이름·색 클래스는 `features/game/utils/moveSymbols.ts` 한 곳에 있다. 자리마다 새로 그리지 않고 아래 셋을 쓴다(`@/features/game` export).

| 컴포넌트 | 모양 | 쓰는 곳 |
|---|---|---|
| `MoveMark` | 색 테두리 + 색 기호의 작은 딱지. 라이트는 크림 바탕, 다크는 바탕 없음 | 기보, 선수 정보 영역, 게임 목록, 퍼즐 메뉴, 분석 결과 |
| `BoardBadge` | 크림 바탕 둥근 사각, 칸의 44%, 도착 칸 오른쪽 위 모서리. 두 테마에서 같다 | 복기·퍼즐·오픈페이지 보드 (퍼즐의 ✓·✗ 포함) |
| `MoveChip` | 연한 색 바탕 + 색 테두리 + 기호와 한국어 이름 | 복기 화면의 현재 수 |

---

## 공유 스타일 (`shared/styles/`)

### 버튼 — `buttonStyles.ts`

| 상수 | 모양 | 예 |
|---|---|---|
| `BTN_PRIMARY` | 호두나무 채움, 흰 글자 (다크: 밝은 갈색 + 어두운 글자) | 게임 가져오기, 가져오기 시작, 다음 퍼즐 |
| `BTN_SECONDARY` | 흰 바탕 + `stone-300` 테두리 | 다시 시도, 필터 초기화, 경기 보러 가기 |
| `ICON_BTN` | 32×32 아이콘만 — `aria-label` 필수 | 폴더 메뉴, 설정 |
| `ICON_BTN_DANGER` | 빨간 아이콘 버튼 | 폴더 삭제 |

크기가 다르면 뒤에 덧붙인다: `` `${BTN_PRIMARY} h-10 w-full` `` (퍼즐 버튼 `features/puzzle/constants.ts`).
주 버튼은 한 화면에 하나다.

### 왼쪽 메뉴 항목 — `navStyles.ts`

| 상수 | 모양 |
|---|---|
| `NAV_ITEM_ACTIVE` | 보드 밝은 칸 배경 + `board-ink` 글자 (지금 보는 항목, `aria-current`·`aria-pressed`) |
| `NAV_ITEM_IDLE` | `stone-700` 글자, 호버 시 옅은 회색 |
| `NAV_ITEM_MUTED` | `stone-500` 글자 (덜 중요한 갈래) |

게임 목록(`GameLnb`), 퍼즐(`PuzzleThemeLnb`, 「내 실전과 비교」 버튼), 패치 노트(`PatchNoteLnb`)가 함께 쓴다. 여백·글자 크기는 메뉴마다 덧붙인다.

---

## 레이아웃

- 본문 폭 `max-w-[1240px]`, 좌우 `px-6`(좁은 화면 `px-4`)
- **왼쪽 메뉴 + 본문**: `md:grid-cols-[236px_minmax(0,1fr)] gap-7`. 메뉴는 카드 없이 놓고 `md:sticky md:top-6`. 좁은 화면에서는 본문 위로 내려가거나(게임 목록·패치 노트) 버튼으로 펼친다(퍼즐 「테마」)
- **보드 + 패널**: `xl:grid-cols-[minmax(0,1fr)_340px]`. 넓은 화면에서 패널은 `xl:absolute xl:inset-0`으로 보드 높이에 맞추고 안에서 스크롤한다
- **복기 화면** (`/games/:id`): 보드 열 + 패널 한 장. 보드 한 변은 `index.css`의 `.review-layout`이 정하는 `--board` = min(남는 높이, 남는 폭)이고 패널 높이도 `--board`다. 패널 안은 위에서부터 머리(목록 링크·이름·탭) → 대국자 두 줄 → 평가 그래프 → 도구 줄 → 기보(남는 높이, 안에서 스크롤) → 현재 수(분류·메모) → 수 이동 버튼. 900px 미만은 한 열로 쌓는다. 상단 메뉴 높이나 본문 여백을 바꾸면 `.review-layout`의 105px도 함께 고친다
- 패널: `rounded-lg bg-white ring-1 ring-stone-200 dark:bg-surface-dark dark:ring-stone-800`
- 스크롤 상자: `[scrollbar-width:thin]`

---

## 공유 컴포넌트 (`shared/components/`)

| 컴포넌트 | 용도 |
|---|---|
| `<Icon name="…">` | 선 아이콘 24×24, 색은 `currentColor`. path는 Lucide(ISC, 고지 `public/THIRD_PARTY_NOTICES.txt`). 이름: `chevronRight` `chevronLeft` `chevronsLeft` `chevronsRight` `help` `list` `folder` `folderPlus` `pencil` `more` `sliders` `note` `trash` `check` `x` `reset` `download` `arrowRight` `clock` `calendar` `stop` `alert`. 새 아이콘은 Lucide에서 path를 가져와 `ICON_PATHS`에 더한다 |
| `<Switch checked onChange label>` | `role="switch"` 켜고 끄기. 켜면 `brand`. 「분석한 게임만」·「푼 퍼즐 포함」 |
| `<Dropdown>` | 네이티브 `<select>` 대신 |
| `<ConfirmDialog>` + `useConfirm()` | `confirm()`·`alert()` 대신. `variant: 'default'`면 확인 버튼이 `brand`, `'danger'`면 빨강. `confirmLabel`만 주면 버튼 하나 |
| `<ContextMenu>` | 우클릭 메뉴 (항목: 액션 / `separator` / `heading`) |
| `<AppIcon size>` | 앱 아이콘(호두나무 타일 + 비숍). 머리글 로고·확인 창 제목 옆. 탭 아이콘은 `public/favicon.svg`, 홈 화면은 `public/apple-touch-icon.png` |
| `<ChessKing color size>` | 백·흑 킹. 다크 모드의 흑 킹은 `KingIcon`(game)처럼 밝은 윤곽선을 준다 |
| `<LoadingSpinner>` · `<ErrorMessage message onRetry>` | 로딩·오류 |
| `<TrashIcon>` | 삭제 아이콘 |

```tsx
// 확인 다이얼로그
const { confirm, dialogProps } = useConfirm()
const ok = await confirm({ title: '게임 삭제', message: '이 게임을 삭제하시겠습니까?', confirmLabel: '삭제', variant: 'danger' })
// JSX에 반드시: <ConfirmDialog {...dialogProps} />
```

### game 기능이 내보내는 표시 컴포넌트 (`@/features/game`)

다른 기능에서 쓸 때는 `index.ts`로 가져온다.

| 컴포넌트 | 용도 |
|---|---|
| `MiniBoard fen` | 작은 보드 그림 (결과 원 없이). 빈 상태 그림에도 쓴다 |
| `TimeModeIcon mode size` | 시간 분류 아이콘 (불릿=총알, 블리츠=번개, 래피드=스톱워치, 클래시컬=모래시계, 일일 체스=해) |

게임 목록 안에서만 쓰는 것: `ResultBoard`(보드 일체형 결과), `PlayersLine`, `KingIcon`, `DateTile`(`compact`), `CpMeter`, `ErrorCounts`, `GameMarks`, `TimeControlChip` (`features/game/components/GameBadges.tsx`·`TimeCategoryIcon.tsx`).

---

## UI 패턴

### 선택 UI (네이티브 select 대신)

| 상황 | 쓸 것 |
|---|---|
| 옵션 2~4개, 항상 보임 | **세그먼트** (아래) |
| 옵션 5개 이상, 공간 부족 | `<Dropdown>` |
| 플랫폼 선택처럼 그림이 필요한 선택 | **카드 선택** (`aria-pressed` + 오른쪽 위 체크 뱃지) |
| 켜고 끄기 | `<Switch>` |

#### 세그먼트

```tsx
<div className="flex gap-1 rounded-md bg-stone-100 p-0.5 dark:bg-white/[0.06]">
  {options.map((o) => (
    <button
      type="button"
      aria-pressed={value === o.value}
      className={`h-8 flex-1 rounded-[5px] text-[13px] transition ${
        value === o.value
          ? 'bg-white font-bold text-stone-900 shadow-sm dark:bg-stone-700 dark:text-white'
          : 'text-stone-600 hover:text-stone-900 dark:text-stone-300 dark:hover:text-white'
      }`}
    >{o.label}</button>
  ))}
</div>
```

### 접이식 (기간 지정, 완료한 테마)

버튼에 `aria-expanded` + `<Icon name="chevronRight">`를 열리면 `rotate-90`. 목록을 접을 때는 `<details>`/`<summary>`도 쓴다(`PuzzleThemeLnb`).

### 상태 메시지

| 상태 | 모양 |
|---|---|
| 빈 상태 | 패널 가운데: 그림(빈 `MiniBoard` 또는 원 아이콘) → 16px 굵은 제목 → 13px `stone-500` 설명 → 버튼 |
| 진행 중 | `role="status"` + 스피너 + 「가져오는 중...」 |
| 오류 | `role="alert"`, `loss` 글자 |
| 완료 | `win` 원 안의 체크 아이콘 + 문장 |

### 결과 표시 (퍼즐)

정답·실패는 원 안의 체크·엑스 아이콘(`bg-win`/`bg-loss`, 흰 아이콘) + 16px 굵은 글자. 머리 배경은 `bg-win/[0.07]`·`bg-loss/[0.07]`.

---

## 타이포그래피

글꼴은 Pretendard Variable.

| 용도 | 클래스 |
|---|---|
| 페이지 제목 | `text-[24px] font-extrabold tracking-tight text-stone-900 dark:text-stone-50` (패치 노트 글 제목은 28px) |
| 패널 제목·라벨 | `text-[13px] font-bold text-stone-800 dark:text-stone-100` |
| 메뉴 갈래 이름 | `text-[12px] font-bold text-stone-400 dark:text-stone-500` |
| 본문·메뉴 항목 | `text-[14px]` / 작은 본문 `text-[13px]` |
| 도움말 | `text-[12px] leading-5 text-stone-500 dark:text-stone-400` |
| 숫자 | `tabular-nums` |

---

## 상단 메뉴 (`app/Layout.tsx`)

- `h-14`, 흰 바탕 + 아래 `border-stone-200` (다크 `bg-header-dark`)
- 로고: `<AppIcon size={28}>` + 「Chessriend」 20px extrabold. 좁은 화면(`< sm`)에서는 아이콘만 보이고 이름은 `sr-only`
- 메뉴: 14px `stone-500`, 지금 화면은 굵은 글자 + 아래 2px `brand` 선. 넘치면 가로로 스크롤(줄바꿈하지 않는다)
- 오른쪽 끝: 설정(`sliders` 아이콘)

## 바닥글

`text-[12px] text-stone-400` — 「Chessriend vX — 내 게임이니까 더 애정을 가질 수 있게」 (버전은 패치 노트 링크)
