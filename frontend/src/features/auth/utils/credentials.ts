/** 백엔드 user/domain/EmailLogin.kt 의 EmailAddress·Password, Account.kt 의 Nickname 과 짝 */
const EMAIL = /^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*@[a-z0-9-]+(\.[a-z0-9-]+)+$/i
const MAX_EMAIL_LENGTH = 254
const MIN_PASSWORD_LENGTH = 8
const MAX_PASSWORD_LENGTH = 128
export const MAX_NICKNAME_LENGTH = 50

export function emailError(email: string): string | undefined {
  const value = email.trim()
  if (value.length <= MAX_EMAIL_LENGTH && EMAIL.test(value)) return undefined
  return '이메일 주소를 확인해 주세요.'
}

/** 새로 정하는 비밀번호가 규칙에 맞는지. 로그인할 때는 보지 않는다 */
export function newPasswordError(password: string): string | undefined {
  if (password.length < MIN_PASSWORD_LENGTH) return `비밀번호는 ${MIN_PASSWORD_LENGTH}자 이상이어야 합니다.`
  if (password.length > MAX_PASSWORD_LENGTH) return '비밀번호가 너무 깁니다.'
  return undefined
}

/** 길이는 입력칸이 {@link MAX_NICKNAME_LENGTH} 에서 막는다 */
export function nicknameError(nickname: string): string | undefined {
  return nickname.trim() === '' ? '닉네임을 입력해 주세요.' : undefined
}
