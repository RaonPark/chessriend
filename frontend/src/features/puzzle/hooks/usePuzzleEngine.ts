import { useCallback, useEffect, useState } from 'react'
import { useStockfish, type EvalResult } from '@/features/game'
import { PUZZLE_EVAL_DEPTH } from '../constants'

/**
 * 퍼즐 분석 보드의 엔진(브라우저 Stockfish).
 * 퍼즐 수순의 장면(시작 장면 + 정답 수마다)을 차례로 평가해 모아 두고, 그다음 지금 보는 장면을 평가한다.
 * 한 장면의 탐색이 끝나야 다음 장면을 맡긴다 — 도중에 장면을 바꾸면 앞 장면은 결과 없이 멈춘다.
 */
export function usePuzzleEngine(lineFens: string[], currentFen: string) {
  const [results, setResults] = useState<Record<string, EvalResult>>({})
  const onResult = useCallback((fen: string, result: EvalResult) => {
    setResults((prev) => ({ ...prev, [fen]: result }))
  }, [])
  const { isReady, evaluation, isEvaluating, evaluationFen, evaluate } = useStockfish({ maxDepth: PUZZLE_EVAL_DEPTH, onResult })

  // 아직 평가하지 않은 장면 중 맨 앞 — 퍼즐 수순이 먼저, 그다음 지금 장면
  const next = [...lineFens, currentFen].find((fen) => !(fen in results))
  useEffect(() => {
    if (!isReady || isEvaluating || !next) return
    evaluate(next)
  }, [isReady, isEvaluating, next, evaluate])

  const finished = results[currentFen]
  return {
    isReady,
    /** 지금 장면의 평가 — 끝난 결과가 없으면 탐색 중인 값(없으면 null) */
    current: finished ?? (evaluationFen === currentFen ? evaluation : null),
    /** 지금 장면의 탐색이 아직 안 끝났는지 */
    isEvaluatingCurrent: finished == null,
    /** 탐색이 끝난 장면의 평가 */
    resultOf: (fen: string): EvalResult | null => results[fen] ?? null,
    /** 퍼즐 수순 평가 진행 */
    lineProgress: { done: lineFens.filter((fen) => fen in results).length, total: lineFens.length },
  }
}
