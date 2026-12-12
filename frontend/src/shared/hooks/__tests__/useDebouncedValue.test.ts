import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { renderHook, act } from '@testing-library/react'
import { useDebouncedValue } from '../useDebouncedValue'

describe('useDebouncedValue', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('처음에는 받은 값을 그대로 돌려준다', () => {
    const { result } = renderHook(() => useDebouncedValue('a', 400))

    expect(result.current).toBe('a')
  })

  it('값이 바뀌어도 지연 시간이 지나기 전에는 이전 값이다', () => {
    const { result, rerender } = renderHook(({ value }) => useDebouncedValue(value, 400), {
      initialProps: { value: 'a' },
    })

    rerender({ value: 'ab' })
    act(() => {
      vi.advanceTimersByTime(399)
    })

    expect(result.current).toBe('a')

    act(() => {
      vi.advanceTimersByTime(1)
    })

    expect(result.current).toBe('ab')
  })

  it('계속 바뀌면 마지막 변경부터 다시 센다', () => {
    const { result, rerender } = renderHook(({ value }) => useDebouncedValue(value, 400), {
      initialProps: { value: 'a' },
    })

    rerender({ value: 'ab' })
    act(() => {
      vi.advanceTimersByTime(300)
    })
    rerender({ value: 'abc' })
    act(() => {
      vi.advanceTimersByTime(300)
    })

    expect(result.current).toBe('a')

    act(() => {
      vi.advanceTimersByTime(100)
    })

    expect(result.current).toBe('abc')
  })
})
