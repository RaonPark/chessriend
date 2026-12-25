import { useCallback, useEffect, useRef, useState } from 'react'
import { createEngineSearch, type EngineSearch, type EvalResult } from '../utils/engineSearch'

interface StockfishEngine {
  uci: (command: string) => void
  listen: (line: string) => void
}

interface StockfishOptions {
  /** 이 깊이에 닿으면 탐색을 끝낸다 */
  maxDepth: number
  /** 이 시간이 지나면 깊이와 상관없이 끝낸다. 없으면 깊이로만 끝낸다 */
  maxTimeMs?: number
  /** 탭이 가려진 동안 멈추고, 돌아오면 끝나지 않은 장면을 이어서 평가한다 */
  pauseWhenHidden?: boolean
  /** 한 포지션의 탐색이 상한까지 끝날 때마다 (그 포지션 FEN, 최종 평가). 여러 포지션을 차례로 평가해 모아 둘 때 쓴다 */
  onResult?: (fen: string, result: EvalResult) => void
}

/** 브라우저 Stockfish(WASM) — 맡긴 포지션을 상한까지 탐색하며 깊어질 때마다 평가를 갱신한다 */
export function useStockfish({ maxDepth, maxTimeMs, pauseWhenHidden = false, onResult }: StockfishOptions) {
  const searchRef = useRef<EngineSearch | null>(null)
  const [isReady, setIsReady] = useState(false)
  const [evaluation, setEvaluation] = useState<EvalResult | null>(null)
  const [isEvaluating, setIsEvaluating] = useState(false)
  /** evaluation이 어느 포지션의 평가인지 — evaluation과 함께 갱신해, 새 탐색의 첫 info 전까지 이전 포지션 값임을 알 수 있다 */
  const [evaluationFen, setEvaluationFen] = useState<string | null>(null)
  const onResultRef = useRef(onResult)
  useEffect(() => {
    onResultRef.current = onResult
  }, [onResult])

  useEffect(() => {
    let cancelled = false
    let engine: StockfishEngine | null = null

    const search = createEngineSearch({
      send: (command) => engine?.uci(command),
      maxDepth,
      maxTimeMs,
      onUpdate: (fen, result) => {
        setEvaluation(result)
        setEvaluationFen(fen)
      },
      onFinish: (fen, result) => onResultRef.current?.(fen, result),
      onSearchingChange: setIsEvaluating,
    })
    searchRef.current = search

    const syncActive = () => search.setActive(engine !== null && !(pauseWhenHidden && document.hidden))

    async function init() {
      try {
        // @ts-expect-error dynamic import of WASM module
        const { default: Stockfish } = await import('@lichess-org/stockfish-web/sf_18_smallnet.js')
        const loaded = await Stockfish()
        if (cancelled) {
          loaded.uci('quit')
          return
        }

        // NNUE 로드
        const nnueName = loaded.getRecommendedNnue(0)
        const nnueResponse = await fetch(`/${nnueName}`)
        if (!nnueResponse.ok) {
          console.warn(`NNUE file not found: ${nnueName}`)
          return
        }
        const nnueData = new Uint8Array(await nnueResponse.arrayBuffer())
        // 받는 사이에 화면을 떠났으면 탐색을 시작하지 않는다
        if (cancelled) {
          loaded.uci('quit')
          return
        }
        loaded.setNnueBuffer(nnueData, 0)

        loaded.listen = search.receive
        loaded.uci('uci')
        loaded.uci('isready')
        engine = loaded
        setIsReady(true)
        syncActive() // 로딩 중에 맡긴 포지션이 있으면 여기서 시작한다
      } catch (err) {
        console.error('Stockfish init failed:', err)
      }
    }

    init()
    document.addEventListener('visibilitychange', syncActive)

    return () => {
      cancelled = true
      document.removeEventListener('visibilitychange', syncActive)
      if (engine) {
        engine.listen = () => {}
        engine.uci('stop')
        engine.uci('quit')
      }
    }
  }, [maxDepth, maxTimeMs, pauseWhenHidden])

  const evaluate = useCallback((fen: string) => searchRef.current?.evaluate(fen), [])

  return { isReady, evaluation, isEvaluating, evaluationFen, evaluate }
}
