# user — 사용자와 로그인

구글(OIDC)로 로그인하고, 쿠키에 담은 토큰으로 로그인 상태를 유지한다. 어느 경로에 로그인이 필요한지도 여기서 정한다. `game`·`patchnote`와 코드를 주고받지 않는 최상위 컨텍스트다.

```
user/
├── domain/
│   ├── User.kt              # 이메일(소문자)·닉네임
│   ├── SocialProfile.kt     # 외부 로그인에서 받은 정보와 첫 닉네임
│   └── LoginTokens.kt       # AccessToken(15분)·RefreshToken(30일, 해시로 저장)
├── port/
│   ├── in/                  # LoginWithSocial · ManageLoginSession(재발급·로그아웃) · GetUser
│   └── out/                 # UserRepository · LoginSessionRepository · AccessTokenIssuer
├── application/             # LoginService · UserService · AuthProperties(chessriend.auth)
└── adapter/
    ├── in/web/              # AuthController · UserController · AuthCookies(쿠키 쓰기·지우기)
    ├── in/security/         # SecurityConfig(공개 경로·CSRF·구글 로그인) · AccessTokenContextRepository · SocialLoginHandler
    └── out/                 # persistence/(jOOQ) · token/(JWT 서명·검증)
```

## 로그인이 이어지는 길

1. `GET /api/auth/oauth2/authorization/google` → 구글 → `GET /api/auth/oauth2/callback/google`
2. `SocialLoginHandler`가 `LoginService.login`으로 사용자를 찾거나 만들고, 쿠키 두 개를 쓴 뒤 `/`로 보낸다. 실패하면 `/login?error=google`
3. 요청마다 `AccessTokenContextRepository`가 `access_token` 쿠키의 JWT를 읽는다. 컨트롤러는 `Principal.name`으로 사용자 ID를 받는다
4. 15분이 지나 401이 나오면 프론트가 `POST /api/auth/refresh`를 부른다. `login_sessions`에 행이 있어야 새 액세스 토큰을 준다
5. 로그아웃은 `login_sessions` 행과 쿠키를 지운다

## 쿠키

| 쿠키 | 내용 | 수명 | 속성 |
|---|---|---|---|
| `access_token` | JWT(HS256, `sub` = 사용자 ID) | 15분 | HttpOnly, Lax, Path=`/` |
| `refresh_token` | 무작위 256비트 | 30일, 쓸 때마다 연장 | HttpOnly, Lax, Path=`/api/auth` |
| `XSRF-TOKEN` | CSRF 토큰. 프론트가 읽어 `X-XSRF-TOKEN` 헤더로 보낸다 | 브라우저 세션 | Lax, Path=`/` |

웹 주소(`CHESSRIEND_WEB_BASE_URL`)가 `https`면 `Secure`가 붙는다.

## 변경 시 주의사항

- **`oauth2ResourceServer()`를 켜지 않는다.** 토큰이 있는 요청의 CSRF 검사를 끄므로, 토큰을 쿠키에서 읽으면 검사가 통째로 꺼진다.
- **새 API는 기본으로 로그인이 필요하다.** 공개하려면 `SecurityConfig`의 공개 경로에 넣고 `SecurityConfigTest`에 더한다.
- **구글 계정은 이메일이 아니라 `sub`로 알아본다.** 이메일이 같아도 `sub`가 다르면 자동으로 잇지 않고 로그인에 실패한다.
- **리프레시 토큰 원문은 저장하거나 로그에 남기지 않는다.** DB에는 SHA-256 해시만 둔다.
- 서버를 여러 대 띄우면 `CHESSRIEND_JWT_SECRET`을 같은 값으로 맞추고, 구글에 다녀오는 동안 쓰는 서버 메모리 세션(`state`·`nonce`)을 옮겨야 한다.
- 실패 주소 `/login?error=google`은 프론트 `features/auth/components/LoginPage.tsx`와 짝이다.
