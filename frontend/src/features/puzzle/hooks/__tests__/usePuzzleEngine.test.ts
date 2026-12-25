import { describe, expect, it, vi, beforeEach } from 'vitest'
import { act, renderHook } from '@testing-library/react'
import type { EvalResult } from '@/features/game'
import { usePuzzleEngine } from '../usePuzzleEngine'

/**
 * 브라우저 Stockfish 대역 — 맡긴 장면을 기록하고, finish()로 그 장면의 탐색을 끝낸다.
 * 실제 훅처럼 탐색이 끝나면 onResult(장면, 결과)를 부르고 isEvaluating 을 내린다.
 */
const engine = vi.hoisted(() => ({
  requested: [] as string[],
  finish: null as ((result: EvalResult) => void) | null,
  live: null as EvalResult | null,
  maxDepth: null as number | null,
}))

vi.mock('@/features/game', async () => {
  const { useCallback, useState } = await import('react')
  return {
    useStockfish: (options: { maxDepth: number; onResult?: (fen: string, result: EvalResult) => void }) => {
      engine.maxDepth = options.maxDepth
      // 대역에서는 맡긴 장면이 곧 evaluation 의 장면
      const [evaluationFen, setEvaluationFen] = useState<string | null>(null)
      const [isEvaluating, setIsEvaluating] = useState(false)
      const evaluate = useCallback((fen: string) => {
        engine.requested.push(fen)
        setEvaluationFen(fen)
        setIsEvaluating(true)
      }, [])
      engine.finish = (result) => {
        setIsEvaluating(false)
        if (evaluationFen) options.onResult?.(evaluationFen, result)
      }
      return { isReady: true, evaluation: engine.live, isEvaluating, evaluationFen, evaluate }
    },
  }
})

const score = (cp: number): EvalResult => ({ cp, mate: null, mateWinner: null, depth: 18, bestMove: 'e2e4' })

function finish(result: EvalResult) {
  act(() => engine.finish?.(result))
}

describe('usePuzzleEngine', () => {
  beforeEach(() => {
    engine.requested = []
    engine.live = null
  })

  it('퍼즐 수순의 장면을 차례로 평가한 뒤 지금 장면을 평가한다', () => {
    const { result } = renderHook(() => usePuzzleEngine(['A', 'B'], 'C'))

    expect(engine.requested).toEqual(['A'])
    expect(result.current.lineProgress).toEqual({ done: 0, total: 2 })

    finish(score(10))
    expect(engine.requested).toEqual(['A', 'B'])
    expect(result.current.lineProgress).toEqual({ done: 1, total: 2 })
    expect(result.current.resultOf('A')).toMatchObject({ cp: 10 })

    finish(score(20))
    finish(score(30))
    expect(engine.requested).toEqual(['A', 'B', 'C'])
    expect(result.current.lineProgress).toEqual({ done: 2, total: 2 })
    expect(result.current.current).toMatchObject({ cp: 30 })
    expect(result.current.isEvaluatingCurrent).toBe(false)
  })

  it('장면마다 서버 분석과 같은 깊이 18에서 끝낸다', () => {
    renderHook(() => usePuzzleEngine(['A'], 'B'))

    expect(engine.maxDepth).toBe(18)
  })

  it('이미 평가한 장면으로 돌아오면 다시 평가하지 않고 모아 둔 값을 쓴다', () => {
    const { result, rerender } = renderHook(({ current }) => usePuzzleEngine(['A'], current), {
      initialProps: { current: 'A' },
    })
    finish(score(10))

    rerender({ current: 'B' })
    finish(score(-50))
    rerender({ current: 'A' })

    expect(engine.requested).toEqual(['A', 'B'])
    expect(result.current.current).toMatchObject({ cp: 10 })
  })

  it('지금 장면을 탐색하는 동안은 탐색 중인 값을 보여 준다', () => {
    engine.live = score(42)
    const { result } = renderHook(() => usePuzzleEngine([], 'A'))

    expect(result.current.isEvaluatingCurrent).toBe(true)
    expect(result.current.current).toMatchObject({ cp: 42 })
  })

  it('다른 장면을 탐색 중이면 지금 장면의 값은 비워 둔다', () => {
    engine.live = score(42)
    const { result } = renderHook(() => usePuzzleEngine(['A'], 'B'))

    expect(engine.requested).toEqual(['A'])
    expect(result.current.current).toBeNull()
  })
})
