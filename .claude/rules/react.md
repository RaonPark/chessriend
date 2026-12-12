---
paths:
  - "frontend/**/*.ts"
  - "frontend/**/*.tsx"
---

# React + State Management

## Server State: React Query

- `useQuery`, `useMutation` for all server data
- Query key factory: `gameKeys.detail(id)` pattern (centralized) — 기능별 `features/*/api/queryKeys.ts`(`gameKeys`·`folderKeys`·`puzzleKeys`)
- Cache invalidation: `onSuccess` → invalidate related query keys
- SSE(가져오기·일괄 분석)는 React Query가 아니라 EventSource 훅으로 받는다 — `useGameImport`, `useBatchAnalysis`
- 상세 규칙: `frontend/CONVENTIONS.md`(구조·네이밍·SSE·금지 패턴), 테스트는 `frontend/TESTING.md`

## Client State: Zustand

- Individual selectors ONLY — Why: 전체 store 구독하면 불필요한 리렌더 발생

```typescript
// ✅
const currentFen = useBoardStore((s) => s.currentFen)

// ❌
const store = useBoardStore()
```

## Component Patterns

- 데이터를 불러오는 컴포넌트는 loading/error/empty 상태를 모두 처리한다
- Reflect mutation pending state in UI

```tsx
// ✅
if (isLoading) return <LoadingSpinner />
if (error) return <ErrorMessage message="..." onRetry={() => refetch()} />

<button disabled={mutation.isPending}>
  {mutation.isPending ? '저장 중...' : '저장'}
</button>
```

## Types & Constants

- TS `enum`은 쓰지 않는다. `tsconfig.app.json`의 `erasableSyntaxOnly: true` 때문에 컴파일 오류다. 문자열 유니온 타입을 쓴다
- 백엔드 enum에 대응하는 유니온은 값을 1:1로 맞춘다 (`be-fe-sync.md`)
- 유니온마다 라벨·설정을 매기는 객체는 `Record<유니온, …>` 타입을 붙여 항목이 빠지면 컴파일 오류가 나게 한다. 리터럴 타입이 필요하면 `as const satisfies Record<…>`
- 상수는 관련 함수와 같은 파일에 둔다. 한 컴포넌트만 쓰면 그 컴포넌트 파일에 둔다. feature 여러 곳에서 쓰는 설정값만 `features/{feature}/constants.ts`

```typescript
// ✅ features/game/types/game.ts — 백엔드 enum과 1:1
export type GameSource = 'LICHESS' | 'CHESS_COM' | 'PGN'

// ✅ features/game/utils/timeCategory.ts — 관련 함수와 같은 파일, Record로 누락 방지
export const TIME_CATEGORY_LABELS: Record<TimeCategory, string> = {
  ULTRABULLET: '울트라불릿',
  // …
  OTHER: '기타',
}

// ❌ enum (컴파일 오류)
enum GameSource { LICHESS, CHESS_COM, PGN }
```

## Feature Boundaries

- 다른 feature의 내부 경로(`@/features/game/utils/...`)를 import하지 않는다. 그 feature의 `index.ts`를 거치거나, 2개 이상 feature가 쓰면 `shared/`로 옮긴다 (`frontend/CONVENTIONS.md`)
- 지금 4곳이 이 규칙을 어긴다(`docs/code-structure-rules.md` 3절). 새 위반을 늘리지 않는다. 남은 4곳은 별도 작업으로 정리한다
