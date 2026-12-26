import { describe, expect, it } from 'vitest'
import { emailError, newPasswordError } from '../credentials'

// 백엔드 EmailLoginTest 와 같은 예
describe('emailError', () => {
  it.each(['alice@example.com', ' Alice.B+chess@Example.CO.KR ', `${'a'.repeat(242)}@example.com`])('받는다: %s', (email) => {
    expect(emailError(email)).toBeUndefined()
  })

  it.each(['', 'alice', 'alice@', '@example.com', 'alice@example', 'a b@example.com', 'a@example.com, b@example.com', '앨리스@example.com', '.alice@example.com', 'alice.@example.com', 'alice..b@example.com', `${'a'.repeat(243)}@example.com`])(
    '받지 않는다: %s',
    (email) => {
      expect(emailError(email)).toBe('이메일 주소를 확인해 주세요.')
    },
  )
})

describe('newPasswordError', () => {
  it('8자 이상 128자 이하를 받는다', () => {
    for (const password of ['12345678', 'a'.repeat(128), '가'.repeat(128)]) expect(newPasswordError(password)).toBeUndefined()
  })

  it('짧거나 길면 이유를 알린다', () => {
    for (const password of ['', '1234567']) expect(newPasswordError(password)).toBe('비밀번호는 8자 이상이어야 합니다.')
    for (const password of ['a'.repeat(129), '가'.repeat(129)]) expect(newPasswordError(password)).toBe('비밀번호가 너무 깁니다.')
  })
})
