export interface EvalResult {
  cp: number | null     // centipawn (백 관점, 양수=백 유리)
  mate: number | null   // mate in N (백 관점, 양수=백 메이트). mate=0은 이미 메이트된 상태.
  mateWinner: 'white' | 'black' | null   // mate=0일 때 승자. 부호가 사라져서 별도 필드로 보존.
  depth: number
  bestMove: string | null  // 엔진 최선수 (UCI, 예: "e2e4", "e7e8q"). 저장된 평가에는 없음.
}

export interface EngineSearchOptions {
  /** 엔진에 UCI 명령을 보낸다 */
  send: (command: string) => void
  /** 이 깊이에 닿으면 탐색을 끝낸다 */
  maxDepth: number
  /** 이 시간이 지나면 깊이와 상관없이 탐색을 끝낸다. 없으면 깊이로만 끝낸다 */
  maxTimeMs?: number
  /** 탐색이 깊어질 때마다 */
  onUpdate: (fen: string, result: EvalResult) => void
  /** 상한에 닿아 탐색이 끝났을 때. 도중에 멈춘 탐색은 알리지 않는다 */
  onFinish: (fen: string, result: EvalResult) => void
  onSearchingChange: (searching: boolean) => void
}

export type EngineSearch = ReturnType<typeof createEngineSearch>

/**
 * UCI `info` 줄 → 백 관점 평가. 점수가 없는 줄과 경계값(lowerbound·upperbound) 줄은 null.
 * 경계값은 "이보다 높다/낮다"일 뿐이라 평가로 쓰면 막대가 튄다. 탐색이 3초를 넘으면 자주 나온다.
 */
export function parseUciInfo(line: string, fen: string): EvalResult | null {
  if (!line.startsWith('info') || /\b(?:lower|upper)bound\b/.test(line)) return null
  const depth = line.match(/\bdepth (\d+)/)
  const score = line.match(/\bscore (cp|mate) (-?\d+)/)
  if (!depth || !score) return null

  // UCI는 둘 차례인 쪽 관점 → 백 관점으로 바꾼다
  const isBlackTurn = fen.split(' ')[1] === 'b'
  const raw = parseInt(score[2])
  const value = isBlackTurn && raw !== 0 ? -raw : raw
  const isMate = score[1] === 'mate'
  return {
    cp: isMate ? null : value,
    mate: isMate ? value : null,
    // mate 0은 "둘 차례인 쪽이 이미 메이트당함". 0에는 부호가 없어 FEN의 차례로 승자를 적는다
    mateWinner: isMate && raw === 0 ? (isBlackTurn ? 'white' : 'black') : null,
    depth: parseInt(depth[1]),
    bestMove: line.match(/\bpv (\S+)/)?.[1] ?? null, // pv의 첫 수가 최선수
  }
}

/**
 * 장면 하나를 상한까지 탐색하고, 장면이 바뀌면 멈추고 새로 시작한다.
 *
 * 엔진은 멈추라는 명령을 받은 뒤에도 이전 탐색의 마지막 점수를 보낸다. UCI 출력에는 어느 장면의 값인지 적혀 있지 않아,
 * 이전 탐색의 `bestmove`를 받기 전에는 새 탐색을 시작하지 않고 그 사이에 온 값은 버린다.
 */
export function createEngineSearch({ send, maxDepth, maxTimeMs, onUpdate, onFinish, onSearchingChange }: EngineSearchOptions) {
  const goCommand = maxTimeMs == null ? `go depth ${maxDepth}` : `go depth ${maxDepth} movetime ${maxTimeMs}`

  let active = false
  /** 평가를 끝내야 할 장면. 끝나면 null */
  let wanted: string | null = null
  /** 엔진이 탐색 중인 장면. bestmove를 받을 때까지 유지한다 */
  let running: string | null = null
  let stopping = false
  /** 마지막으로 끝까지 탐색한 장면 */
  let finished: string | null = null
  let latest: { fen: string; result: EvalResult } | null = null

  function startWanted() {
    if (!active || wanted === null || running !== null) return
    running = wanted
    finished = null
    if (latest?.fen !== running) latest = null
    onSearchingChange(true)
    send(`position fen ${running}`)
    send(goCommand)
  }

  function stopRunning() {
    if (running === null || stopping) return
    stopping = true
    send('stop')
  }

  function handleBestMove() {
    if (running === null) return
    const fen = running
    const wasStopped = stopping
    running = null
    stopping = false

    if (wasStopped) {
      startWanted()
      if (running === null) onSearchingChange(false)
      return
    }
    wanted = null
    finished = fen
    onSearchingChange(false)
    if (latest) onFinish(fen, latest.result)
  }

  return {
    /** 이 장면을 평가한다. 이미 탐색 중이거나 막 끝낸 장면이면 그대로 둔다 */
    evaluate(fen: string) {
      wanted = fen === finished ? null : fen
      if (wanted === null) return
      if (running === null) startWanted()
      else if (running !== fen) stopRunning()
    },

    /** 엔진을 쓸 수 있는지. 끄면 멈추고, 다시 켜면 끝나지 않은 장면을 이어서 평가한다 */
    setActive(next: boolean) {
      active = next
      if (active) startWanted()
      else stopRunning()
    },

    /** 엔진이 내보낸 한 줄 */
    receive(line: string) {
      if (line.startsWith('bestmove')) {
        handleBestMove()
        return
      }
      if (running === null || stopping) return
      const result = parseUciInfo(line, running)
      // 같은 장면을 다시 시작했으면 앞서 본 깊이를 따라잡을 때까지 기존 값을 유지한다
      if (!result || (latest && result.depth < latest.result.depth)) return
      latest = { fen: running, result }
      onUpdate(running, result)
    },
  }
}
