import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue'
import { fetchImportStatus } from '../api/gameApi'
import { gameKeys } from '../api/queryKeys'
import type { GameSource } from '../types/game'

/** 닉네임 입력이 이만큼 멈추면 상태를 조회한다 */
export const IMPORT_STATUS_DEBOUNCE_MS = 400

/**
 * 남은 초. 끝나는 시각(`endsAt`)과 지금으로 세되, 서버가 알려 준 초(`maxSeconds`)를 넘지 않는다.
 * 올려 세므로 0.2초 남아도 1초다 — 서버도 올려 세므로 0이 되기 전에 누르면 막힌다.
 */
export function secondsLeft(endsAt: number, now: number, maxSeconds: number): number {
  if (maxSeconds <= 0) return 0
  return Math.min(maxSeconds, Math.max(0, Math.ceil((endsAt - now) / 1000)))
}

/**
 * 가져오기 상태 — 마지막으로 가져온 게임 시각과 1초마다 줄어드는 쿨다운.
 * 닉네임 입력이 멈춘 뒤에만 조회하고, 입력 중(아직 조회 안 한 닉네임)에는 상태가 없는 것으로 본다.
 */
export function useImportStatus(source: GameSource, username: string) {
  const trimmed = username.trim()
  const debounced = useDebouncedValue(trimmed, IMPORT_STATUS_DEBOUNCE_MS)

  const { data } = useQuery({
    queryKey: gameKeys.importStatus(source, debounced),
    queryFn: async () => {
      const status = await fetchImportStatus(source, debounced)
      // 끝나는 시각은 받은 순간부터 센다 (캐시에서 다시 꺼내도 맞도록 절대 시각으로 둔다)
      return { ...status, cooldownEndsAt: Date.now() + status.cooldownRemainingSeconds * 1000 }
    },
    enabled: debounced !== '',
    // 다른 탭에서 가져왔을 수도 있으니 닉네임을 다시 고르면 새로 조회한다
    staleTime: 0,
  })

  const current = debounced === trimmed ? data : undefined
  const cooldownSeconds = useSecondsLeft(current?.cooldownEndsAt ?? 0, current?.cooldownRemainingSeconds ?? 0)

  return {
    latestGameAt: current?.latestGameAt ?? null,
    cooldownSeconds,
  }
}

function useSecondsLeft(endsAt: number, maxSeconds: number): number {
  // 0으로 시작해도 secondsLeft 가 maxSeconds 로 막아 준다. 첫 틱(0ms)에서 바로 지금 시각으로 맞춘다
  const [now, setNow] = useState(0)

  useEffect(() => {
    if (maxSeconds <= 0) return
    const tick = () => {
      const t = Date.now()
      setNow(t)
      if (t >= endsAt) clearInterval(timer)
    }
    const first = setTimeout(tick, 0)
    const timer = setInterval(tick, 1000)
    return () => {
      clearTimeout(first)
      clearInterval(timer)
    }
  }, [endsAt, maxSeconds])

  return secondsLeft(endsAt, now, maxSeconds)
}
