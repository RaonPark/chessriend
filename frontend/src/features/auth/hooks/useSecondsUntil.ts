import { useCallback, useSyncExternalStore } from 'react'

const TICK_MS = 250

function subscribe(onTick: () => void): () => void {
  const timer = setInterval(onTick, TICK_MS)
  return () => clearInterval(timer)
}

/** time(ms)까지 남은 초. 지났으면 0. 초가 바뀔 때만 다시 그린다 */
export function useSecondsUntil(time: number): number {
  const secondsLeft = useCallback(() => Math.max(0, Math.ceil((time - Date.now()) / 1000)), [time])
  return useSyncExternalStore(subscribe, secondsLeft)
}
