/** 내 계정의 로그인 수단 (`GET /api/users/me/account`) */
export interface Account {
  hasPassword: boolean
  /** 연결된 구글 계정. 없으면 null. 주소를 아직 모르면 email만 null (다음에 구글로 로그인할 때 채워진다) */
  google: { email: string | null } | null
}

/** 구글에 다녀온 결과. 백엔드 SocialLoginHandler가 `/account?google=` 로 준다 */
export type GoogleLinkOutcome = 'linked' | 'used' | 'failed'
