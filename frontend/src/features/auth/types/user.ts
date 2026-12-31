/** 로그인한 사용자 (`GET /api/users/me`) */
export interface User {
  /** Snowflake라 문자열로 온다 */
  id: string
  email: string
  nickname: string
  /** 이메일로 가입했는지. 구글로 가입한 계정에는 비밀번호가 없다 */
  hasPassword: boolean
}
