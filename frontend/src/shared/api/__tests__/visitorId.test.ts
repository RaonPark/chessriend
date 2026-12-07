import { afterEach, describe, expect, it, vi } from 'vitest'
import { createUuid, getVisitorId, visitorHeaders, VISITOR_ID_HEADER } from '../visitorId'

const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/

describe('visitorId', () => {
  afterEach(() => {
    localStorage.clear()
    vi.restoreAllMocks()
  })

  it('처음엔 만들어 저장하고, 이후엔 같은 ID 를 돌려준다', () => {
    const first = getVisitorId()
    expect(first).toMatch(UUID_V4)
    expect(localStorage.getItem('chessriend-visitor-id')).toBe(first)
    expect(getVisitorId()).toBe(first)
  })

  it('저장된 값이 UUID 가 아니면 새로 만든다', () => {
    localStorage.setItem('chessriend-visitor-id', 'garbage')
    expect(getVisitorId()).toMatch(UUID_V4)
  })

  it('localStorage 를 못 쓰면 이 탭에서만 같은 ID 를 쓴다', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked')
    })
    const id = getVisitorId()
    expect(id).toMatch(UUID_V4)
    expect(getVisitorId()).toBe(id)
  })

  it('헤더 이름은 X-Visitor-Id', () => {
    expect(visitorHeaders()).toEqual({ [VISITOR_ID_HEADER]: getVisitorId() })
    expect(VISITOR_ID_HEADER).toBe('X-Visitor-Id')
  })

  it('crypto.randomUUID 가 없어도(http 배포) v4 UUID 를 만든다', () => {
    const original = crypto.randomUUID
    Object.defineProperty(crypto, 'randomUUID', { value: undefined, configurable: true })
    try {
      expect(createUuid()).toMatch(UUID_V4)
    } finally {
      Object.defineProperty(crypto, 'randomUUID', { value: original, configurable: true })
    }
  })
})
