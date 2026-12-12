import { describe, expect, it } from 'vitest'
import { createPatchNoteSummary } from '@/test/mocks/fixtures'
import {
  compareVersions,
  formatPatchDate,
  formatPatchDateShort,
  groupByMinor,
  PATCH_TYPE_LABELS,
  versionGroup,
} from '../patchVersion'

describe('compareVersions', () => {
  it('자리마다 숫자로 비교한다 — 1.10.0 이 1.9.0 보다 새 버전', () => {
    expect(compareVersions('1.10.0', '1.9.0')).toBeGreaterThan(0)
    expect(compareVersions('1.9.0', '1.10.0')).toBeLessThan(0)
  })

  it('앞자리가 먼저다 — 2.0.0 > 1.9.9', () => {
    expect(compareVersions('2.0.0', '1.9.9')).toBeGreaterThan(0)
  })

  it('셋째 자리까지 본다 — 1.2.1 > 1.2.0', () => {
    expect(compareVersions('1.2.1', '1.2.0')).toBeGreaterThan(0)
  })

  it('같으면 0', () => {
    expect(compareVersions('1.2.0', '1.2.0')).toBe(0)
  })

  it('형식이 아닌 값은 어떤 버전보다도 옛 버전으로 본다', () => {
    expect(compareVersions('1.0.0', 'abc')).toBeGreaterThan(0)
    expect(compareVersions('1.2', '0.0.1')).toBeLessThan(0)
    expect(compareVersions('abc', 'xyz')).toBe(0)
  })
})

describe('versionGroup', () => {
  it('앞 두 자리', () => {
    expect(versionGroup('1.2.1')).toBe('1.2')
    expect(versionGroup('10.0.0')).toBe('10.0')
  })
})

describe('groupByMinor', () => {
  it('받은 순서(최신부터)를 지키며 앞 두 자리로 묶는다', () => {
    const notes = ['1.2.1', '1.2.0', '1.1.0', '1.0.0'].map((version) => createPatchNoteSummary({ version }))

    const groups = groupByMinor(notes)

    expect(groups.map((g) => g.group)).toEqual(['1.2', '1.1', '1.0'])
    expect(groups[0].notes.map((n) => n.version)).toEqual(['1.2.1', '1.2.0'])
  })

  it('빈 목록이면 빈 묶음', () => {
    expect(groupByMinor([])).toEqual([])
  })
})

describe('날짜', () => {
  it('formatPatchDate: 2026-12-12 → 2026.12.12', () => {
    expect(formatPatchDate('2026-12-12')).toBe('2026.12.12')
  })

  it('formatPatchDateShort: 2026-12-07 → 12.07', () => {
    expect(formatPatchDateShort('2026-12-07')).toBe('12.07')
  })
})

describe('PATCH_TYPE_LABELS', () => {
  it('세 종류 모두 라벨이 있다', () => {
    expect(PATCH_TYPE_LABELS).toEqual({ MAJOR: '대규모 업데이트', MINOR: '업데이트', PATCH: '패치' })
  })
})
