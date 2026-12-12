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

/** 평가 점수 표기 (백 기준): +0.3 · -3.6 · 0.0 · +M3 · -M2 · 메이트된 장면은 1-0 / 0-1 */
export function formatScore(score: { cp: number | null; mate: number | null; mateWinner: 'white' | 'black' | null }): string {
  if (score.mate != null) {
    if (score.mate === 0) return score.mateWinner === 'black' ? '0-1' : '1-0'
    return `${score.mate > 0 ? '+' : '-'}M${Math.abs(score.mate)}`
  }
  if (score.cp == null) return ''
  if (score.cp === 0) return '0.0'
  return `${score.cp > 0 ? '+' : '-'}${(Math.abs(score.cp) / 100).toFixed(1)}`
}
