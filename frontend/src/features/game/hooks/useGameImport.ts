import { useCallback, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { ensureSession } from '@/shared/api/apiClient'
import { createImportEventSource } from '../api/gameApi'
import { gameKeys } from '../api/queryKeys'
import type { GameResponse, ImportParams } from '../types/game'

interface ImportState {
  isImporting: boolean
  importedGames: GameResponse[]
  /** 정상으로 끝났지만 새 게임이 없었다 — 오류가 아니라 안내로 보여 준다 */
  noNewGames: boolean
  /** 최신 게임만 받아서, 전에 가져온 게임과의 사이에 빠진 게임이 있을 수 있다 */
  mayHaveGap: boolean
  error: string | null
}

const INITIAL_STATE: ImportState = { isImporting: false, importedGames: [], noNewGames: false, mayHaveGap: false, error: null }

export function useGameImport() {
  const queryClient = useQueryClient()
  const eventSourceRef = useRef<EventSource | null>(null)
  // close() 직후에도 큐에 남은 SSE 이벤트가 디스패치될 수 있음. 세대(generation)로 무효화한다.
  const generationRef = useRef(0)
  const [state, setState] = useState<ImportState>(INITIAL_STATE)

  /** @param latestGameAt 시작하기 전에 마지막으로 가져온 게임 시각. 끝난 뒤 사이가 빌 수 있는지 볼 때 쓴다 */
  const startImport = useCallback((params: ImportParams, latestGameAt: string | null = null) => {
    // 이전 연결 정리 + 세대 갱신 → 이전 세션의 잔여 이벤트 무효화
    eventSourceRef.current?.close()
    eventSourceRef.current = null
    const myGen = ++generationRef.current

    setState({ ...INITIAL_STATE, isImporting: true })
    let receivedCount = 0
    let oldestPlayedAt = Infinity

    let completed = false
    const isStale = () => generationRef.current !== myGen

    const fail = () => {
      setState((prev) => ({
        ...prev,
        isImporting: false,
        error: receivedCount > 0 ? null : '가져오는 중 오류가 발생했습니다.',
      }))
      queryClient.invalidateQueries({ queryKey: gameKeys.lists() })
      // EventSource는 429(쿨다운)를 읽지 못한다 — 상태를 다시 받아 화면이 쿨다운을 보여 주게 한다.
      // 로그인이 끝난 경우도 이 요청이 401을 받아 로그인 페이지로 넘어간다
      queryClient.invalidateQueries({ queryKey: gameKeys.importStatuses() })
    }

    const connect = () => {
      const es = createImportEventSource(params)
      eventSourceRef.current = es

      es.onmessage = (event) => {
        if (isStale()) return
        const game: GameResponse = JSON.parse(event.data)
        receivedCount++
        oldestPlayedAt = Math.min(oldestPlayedAt, Date.parse(game.playedAt))
        setState((prev) => ({
          ...prev,
          importedGames: [...prev.importedGames, game],
        }))
      }

      // 서버에서 스트림 정상 완료 시 전송하는 이벤트
      es.addEventListener('complete', () => {
        if (isStale()) return
        completed = true
        es.close()
        setState((prev) => ({
          ...prev,
          isImporting: false,
          noNewGames: receivedCount === 0,
          // 확인한 N판이 모두 새 게임이고 마지막 게임까지 닿지 않았다. 딱 N판이 새 게임이어도 참이라 「있을 수 있다」까지만 안다
          mayHaveGap:
            !params.since && !params.until && latestGameAt !== null &&
            receivedCount === params.max && oldestPlayedAt > Date.parse(latestGameAt),
        }))
        queryClient.invalidateQueries({ queryKey: gameKeys.lists() })
        // 성공하면 서버가 쿨다운을 건다 → 상태(남은 초·마지막 게임 시각)를 다시 받는다
        queryClient.invalidateQueries({ queryKey: gameKeys.importStatuses() })
      })

      es.onerror = () => {
        es.close()
        if (isStale() || completed) return
        fail()
      }
    }

    ensureSession().then(
      () => { if (!isStale()) connect() },
      () => { if (!isStale()) fail() },
    )
  }, [queryClient])

  const cancelImport = useCallback(() => {
    // 세대를 먼저 올려서 큐에 남은 onmessage/onerror가 더 이상 상태를 바꾸지 못하게 한다.
    generationRef.current++
    eventSourceRef.current?.close()
    eventSourceRef.current = null
    setState((prev) => ({ ...prev, isImporting: false }))
  }, [])

  return {
    ...state,
    startImport,
    cancelImport,
  }
}
