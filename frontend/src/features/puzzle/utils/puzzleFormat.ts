import { formatNumberedMove } from '@/features/game/utils/moveNumber'

/**
 * 수순 표기: 첫 수와 백의 수에만 수번을 붙인다.
 * 예) 시작 ply 45(흑) → "23...Qxd8+ 24.Qxd8 Rxd8#"
 */
export function formatLine(startPly: number, sans: string[]): string {
  return sans
    .map((san, i) => {
      const ply = startPly + i
      return i === 0 || ply % 2 === 0 ? formatNumberedMove(ply, san) : san
    })
    .join(' ')
}

export function formatPlayedDate(iso: string): string {
  return new Date(iso).toLocaleDateString('ko-KR', { year: 'numeric', month: 'short', day: 'numeric' })
}
