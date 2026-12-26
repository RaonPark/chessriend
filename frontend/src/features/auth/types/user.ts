/** 로그인한 사용자 (`GET /api/users/me`) */
export interface User {
  /** Snowflake라 문자열로 온다 */
  id: string
  email: string
  nickname: string
}
