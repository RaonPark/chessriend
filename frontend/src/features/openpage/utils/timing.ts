import type { CSSProperties } from 'react'

/** 움직임이 시작하는 때(초) — openpage.css의 --d. 그 밖의 CSS 변수나 스타일은 extra로 더한다 */
export function at(seconds: number, extra: Record<string, string> = {}): CSSProperties {
  return { '--d': `${seconds}s`, ...extra } as CSSProperties
}
