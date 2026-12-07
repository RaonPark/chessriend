import { useMutation, useQueryClient } from '@tanstack/react-query'
import { recordPuzzleAttempt } from './puzzleApi'
import { puzzleKeys } from './queryKeys'
import type { PuzzleOutcome } from '../types/puzzle'

interface RecordAttemptArgs {
  puzzleId: string
  outcome: PuzzleOutcome
  hintUsed: boolean
}

/**
 * 퍼즐 결과 기록 — 결과가 정해지는 순간(첫 오답·정답 보기·한 번에 풂) 한 번 보낸다.
 * 성공하면 테마 칩의 남은 수를 다시 받는다. 실패해도 풀이는 그대로 진행한다(그 퍼즐이 나중에 다시 나올 뿐).
 */
export function useRecordPuzzleAttempt() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ puzzleId, outcome, hintUsed }: RecordAttemptArgs) =>
      recordPuzzleAttempt(puzzleId, { outcome, hintUsed }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: puzzleKeys.themes() }),
  })
}
