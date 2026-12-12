import { create } from 'zustand'
import { createJSONStorage, persist } from 'zustand/middleware'
import { compareVersions } from '../utils/patchVersion'

interface PatchNoteState {
  /** 이 브라우저에서 마지막으로 본 패치 노트 버전. 처음 온 브라우저는 null */
  lastSeenVersion: string | null
  /** [version]을 본 것으로 기록한다. 이미 더 새 버전을 봤으면 그대로 둔다 */
  markSeen: (version: string) => void
}

// 서버에 둘 필요 없는 브라우저별 기록 → localStorage (퍼즐 풀이 기록처럼 브라우저마다 따로)
export const usePatchNoteStore = create<PatchNoteState>()(
  persist(
    (set) => ({
      lastSeenVersion: null,
      markSeen: (version) =>
        set((state) =>
          state.lastSeenVersion != null && compareVersions(version, state.lastSeenVersion) <= 0
            ? state
            : { lastSeenVersion: version },
        ),
    }),
    {
      name: 'chessriend-patch-notes',
      storage: createJSONStorage(() => localStorage),
    },
  ),
)
