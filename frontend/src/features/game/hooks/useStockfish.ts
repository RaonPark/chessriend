import { useCallback, useEffect, useRef, useState } from 'react'
import { ANALYSIS_DEPTH } from '../constants'

export interface EvalResult {
  cp: number | null     // centipawn (백 관점, 양수=백 유리)
  mate: number | null   // mate in N (백 관점, 양수=백 메이트). mate=0은 이미 메이트된 상태.
  mateWinner: 'white' | 'black' | null   // mate=0일 때 승자. 부호가 사라져서 별도 필드로 보존.
  depth: number
  bestMove: string | null  // 엔진 최선수 (UCI, 예: "e2e4", "e7e8q"). 캐시된 평가에는 없음.
}

interface StockfishOptions {
  /** 한 포지션의 탐색이 끝날 때마다 (그 포지션 FEN, 최종 평가). 여러 포지션을 차례로 평가해 모아 둘 때 쓴다 */
  onResult?: (fen: string, result: EvalResult) => void
}

export function useStockfish(depth = ANALYSIS_DEPTH, { onResult }: StockfishOptions = {}) {
  const engineRef = useRef<{ uci: (cmd: string) => void; listen: (line: string) => void } | null>(null)
  const [isReady, setIsReady] = useState(false)
  const [evaluation, setEvaluation] = useState<EvalResult | null>(null)
  const [isEvaluating, setIsEvaluating] = useState(false)
  /** evaluation이 어느 포지션의 평가인지 — evaluation과 함께 갱신해, 새 탐색의 첫 info 전까지 이전 포지션 값임을 알 수 있다 */
  const [evaluationFen, setEvaluationFen] = useState<string | null>(null)
  const onResultRef = useRef(onResult)
  useEffect(() => {
    onResultRef.current = onResult
  }, [onResult])
  const pendingFenRef = useRef<string | null>(null)
  const currentFenRef = useRef<string>('')
  // 마지막 info를 누적하고, bestmove 시점에 반영
  const latestInfoRef = useRef<EvalResult | null>(null)
  const searchIdRef = useRef(0)

  useEffect(() => {
    let cancelled = false

    async function init() {
      try {
        // @ts-expect-error dynamic import of WASM module
        const { default: Stockfish } = await import('@lichess-org/stockfish-web/sf_18_smallnet.js')
        const engine = await Stockfish()

        if (cancelled) return

        // NNUE 로드
        const nnueName = engine.getRecommendedNnue(0)
        const nnueResponse = await fetch(`/${nnueName}`)
        if (!nnueResponse.ok) {
          console.warn(`NNUE file not found: ${nnueName}`)
          return
        }
        const nnueData = new Uint8Array(await nnueResponse.arrayBuffer())
        engine.setNnueBuffer(nnueData, 0)

        engine.listen = (line: string) => {
          if (line.startsWith('info') && line.includes(' score ')) {
            const depthMatch = line.match(/\bdepth (\d+)/)
            const cpMatch = line.match(/\bscore cp (-?\d+)/)
            const mateMatch = line.match(/\bscore mate (-?\d+)/)

            if (depthMatch) {
              const d = parseInt(depthMatch[1])
              // UCI는 side-to-move 관점 → 백 관점으로 정규화
              const fen = currentFenRef.current
              const isBlackTurn = fen.split(' ')[1] === 'b'
              const flip = isBlackTurn ? -1 : 1
              // pv의 첫 수가 현재 최선수
              const bestMove = line.match(/\bpv (\S+)/)?.[1] ?? null

              if (cpMatch) {
                latestInfoRef.current = { cp: parseInt(cpMatch[1]) * flip, mate: null, mateWinner: null, depth: d, bestMove }
              } else if (mateMatch) {
                const m = parseInt(mateMatch[1])
                // UCI에서 mate 0은 "side-to-move가 이미 메이트당함" → 0에는 부호가 없어 flip이 무의미하므로
                // FEN의 차례를 보고 승자를 명시적으로 기록한다.
                const mateWinner: 'white' | 'black' | null = m === 0
                  ? (isBlackTurn ? 'white' : 'black')
                  : null
                latestInfoRef.current = { cp: null, mate: m * flip, mateWinner, depth: d, bestMove }
              }

              // depth 진행 중에도 UI 업데이트 (최신 depth만)
              if (latestInfoRef.current) {
                setEvaluation({ ...latestInfoRef.current })
                setEvaluationFen(fen)
              }
            }
          }

          if (line.startsWith('bestmove')) {
            // 최종 결과 확정 — latestInfoRef가 비어있으면 직전 evaluate()가 보낸 stop에 대한
            // 응답으로 도착한 빈 bestmove. 이걸 처리하면 새로 시작한 search의 isEvaluating을
            // 잘못 false로 떨어뜨려 EvalBar가 50:50 + 빈 숫자로 멈춰 보인다.
            if (latestInfoRef.current) {
              setEvaluation({ ...latestInfoRef.current })
              setEvaluationFen(currentFenRef.current)
              setIsEvaluating(false)
              onResultRef.current?.(currentFenRef.current, { ...latestInfoRef.current })
            }
          }
        }

        engine.uci('uci')
        engine.uci('isready')
        engineRef.current = engine
        setIsReady(true)

        // 초기화 중 대기 중인 FEN이 있으면 평가
        if (pendingFenRef.current) {
          const fen = pendingFenRef.current
          currentFenRef.current = fen
          pendingFenRef.current = null
          latestInfoRef.current = null
          engine.uci('ucinewgame')
          engine.uci(`position fen ${fen}`)
          engine.uci(`go depth ${depth}`)
          setIsEvaluating(true)
        }
      } catch (err) {
        console.error('Stockfish init failed:', err)
      }
    }

    init()

    return () => {
      cancelled = true
      engineRef.current?.uci('quit')
    }
  }, [depth])

  const evaluate = useCallback((fen: string) => {
    currentFenRef.current = fen
    latestInfoRef.current = null
    searchIdRef.current++

    const engine = engineRef.current
    if (!engine) {
      pendingFenRef.current = fen
      return
    }
    engine.uci('stop')
    engine.uci(`position fen ${fen}`)
    engine.uci(`go depth ${depth}`)
    setIsEvaluating(true)
  }, [depth])

  return { isReady, evaluation, isEvaluating, evaluationFen, evaluate }
}
