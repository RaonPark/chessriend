/** ply(0 = 백의 첫 수) → "2.Nf3"(백) / "2...Bc5"(흑) */
export function formatNumberedMove(ply: number, san: string): string {
  const moveNumber = Math.floor(ply / 2) + 1
  return ply % 2 === 0 ? `${moveNumber}.${san}` : `${moveNumber}...${san}`
}

/**
 * 변형선 j번째 수의 ply.
 * 변형선은 메인라인 startMoveIndex 수 "이후" 포지션에서 시작한다 (-1 = 초기 포지션).
 */
export function variationMovePly(startMoveIndex: number, indexInVariation: number): number {
  return startMoveIndex + 1 + indexInVariation
}

/** 시작 장면부터의 수순 → "1. e4 e5 2. Nf3 Nc6" (오프닝 머리판) */
export function formatMoveSequence(sans: string[]): string {
  return sans.map((san, ply) => (ply % 2 === 0 ? `${ply / 2 + 1}. ${san}` : san)).join(' ')
}
