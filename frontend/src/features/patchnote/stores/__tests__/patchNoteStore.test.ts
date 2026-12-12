import { beforeEach, describe, expect, it } from 'vitest'
import { usePatchNoteStore } from '../patchNoteStore'

describe('patchNoteStore', () => {
  beforeEach(() => {
    localStorage.clear()
    usePatchNoteStore.setState({ lastSeenVersion: null })
  })

  it('처음에는 본 버전이 없다', () => {
    expect(usePatchNoteStore.getState().lastSeenVersion).toBeNull()
  })

  it('markSeen 으로 본 버전을 기록한다', () => {
    usePatchNoteStore.getState().markSeen('1.2.0')

    expect(usePatchNoteStore.getState().lastSeenVersion).toBe('1.2.0')
  })

  it('더 새 버전을 보면 바꾼다 — 숫자로 비교(1.10.0 > 1.9.0)', () => {
    usePatchNoteStore.getState().markSeen('1.9.0')
    usePatchNoteStore.getState().markSeen('1.10.0')

    expect(usePatchNoteStore.getState().lastSeenVersion).toBe('1.10.0')
  })

  it('옛 버전을 봐도 되돌리지 않는다', () => {
    usePatchNoteStore.getState().markSeen('1.2.1')
    usePatchNoteStore.getState().markSeen('1.1.0')

    expect(usePatchNoteStore.getState().lastSeenVersion).toBe('1.2.1')
  })

  it('localStorage(chessriend-patch-notes)에 남는다', () => {
    usePatchNoteStore.getState().markSeen('1.2.1')

    expect(JSON.parse(localStorage.getItem('chessriend-patch-notes') ?? '{}').state.lastSeenVersion).toBe('1.2.1')
  })
})
