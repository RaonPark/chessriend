# user — 사용자와 로그인

구글(OIDC)이나 이메일로 로그인하고, 쿠키에 담은 토큰으로 로그인 상태를 유지한다. 어느 경로에 로그인이 필요한지도 여기서 정한다. `game`·`patchnote`와 코드를 주고받지 않는 최상위 컨텍스트다.

```
user/
├── domain/
│   ├── User.kt              # 이메일(소문자)·닉네임
│   ├── Account.kt           # 로그인 수단·Nickname(입력 규칙)·PasswordProof(비밀번호를 확인했다는 증표)
│   ├── SocialProfile.kt     # 외부 로그인에서 받은 정보와 첫 닉네임
│   ├── LoginTokens.kt       # AccessToken(15분)·RefreshToken(30일, 해시로 저장)
│   ├── EmailLogin.kt        # EmailAddress·Password(입력 규칙)·LoginCredential
│   ├── EmailSignup.kt       # SignupId·SignupCode(6자리)·EmailSignup(코드를 기다리는 가입)
│   ├── PasswordResetToken.kt
│   └── SecretTokens.kt      # 무작위 토큰 생성과 SHA-256
├── port/
│   ├── in/                  # LoginWithSocial · LoginWithEmail · SignUpWithEmail · ResetPassword · ManageLoginSession · GetUser · ManageAccount · LinkSocialAccount
│   └── out/                 # Repository 4개 · AccessTokenIssuer · PasswordHasher · AuthMailSender
├── application/             # 서비스 7개 · LoginSessionOpener(로그인시키기) · PasswordVerifier(비밀번호 확인) · EmailAccountWriter·SocialLinkWriter(확인 뒤 저장) · AuthLimiters(횟수 제한) · AuthProperties
└── adapter/
    ├── in/web/              # AuthController(재발급·로그아웃) · EmailAuthController(가입·로그인·재설정) · UserController · AccountController(계정 페이지) · AuthCookies
    ├── in/security/         # SecurityConfig(공개 경로·CSRF·구글 로그인) · AccessTokenContextRepository · SocialLoginHandler · GoogleLinkFlow(구글 연결)
    └── out/                 # persistence/(jOOQ) · token/(JWT) · crypto/(Argon2id) · mail/(SMTP)
```

## 로그인이 이어지는 길

1. `GET /api/auth/oauth2/authorization/google` → 구글 → `GET /api/auth/oauth2/callback/google`
2. `SocialLoginHandler`가 `LoginService.login`으로 사용자를 찾거나 만들고, 쿠키 두 개를 쓴 뒤 `/`로 보낸다. 실패하면 `/login?error=google`, 그 이메일의 계정이 이미 있어 거절했으면 `/login?error=registered`
3. 요청마다 `AccessTokenContextRepository`가 `access_token` 쿠키의 JWT를 읽는다. 컨트롤러는 `Principal.name`으로 사용자 ID를 받는다
4. 15분이 지나 401이 나오면 프론트가 `POST /api/auth/refresh`를 부른다. `login_sessions`에 행이 있어야 새 액세스 토큰을 준다
5. 로그아웃은 `login_sessions` 행과 쿠키를 지운다

## 이메일 가입과 재설정

1. `POST /api/auth/signup` → `email_signups`에 저장하고 코드를 메일로 보낸다. 이때는 `users`에 아무것도 만들지 않는다
2. `POST /api/auth/signup/verify` → 코드가 맞으면 사용자를 만들고 로그인시킨다. 같은 이메일의 사용자가 있으면 그 계정에 비밀번호를 정한다
3. `POST /api/auth/password-reset` → 가입된 이메일이면 링크를 보낸다. 응답은 가입 여부와 상관없이 같다
4. `POST /api/auth/password-reset/confirm` → 비밀번호를 바꾸고 `login_sessions`를 모두 지운다. 이미 나간 액세스 토큰은 길어야 15분 뒤에 끝난다

## 계정 페이지

- 비밀번호 변경, 구글 연결, 연결 끊기는 지금 비밀번호를 다시 확인한다(`PasswordVerifier`, 틀린 횟수는 로그인과 함께 센다). 비밀번호가 없는 계정은 재설정 메일로 먼저 만든다
- 비밀번호를 바꾸거나 구글을 끊으면 `login_sessions`를 모두 지우고 지금 브라우저에만 새 쿠키를 준다
- 구글 연결: `POST /api/users/me/google/link`가 구글 주소를 주고, 세션에 `state`와 증표를 적는다(`GoogleLinkFlow`). 로그인과 같은 콜백으로 돌아오면 `SocialLoginHandler`가 `state`를 맞춰 보고 `/account?google=linked|used|failed`로 보낸다

## 제한

| 제한 | 값 |
|---|---|
| 가입 코드 | 10분, 5번 틀리면 끝. 다시 받으면 새로 시작 |
| 가입 코드 확인(하루) | 같은 이메일 20번(한 네트워크는 10번), 같은 네트워크 50번 |
| 재설정 링크 | 30분, 한 번 |
| 메일(1시간) | 같은 이메일 10통(한 네트워크는 5통)·60초에 1통, 같은 네트워크 20통 |
| 로그인 | 같은 이메일·같은 네트워크에서 10분에 10번 틀리면 10분 막음. 이메일을 바꿔도 같은 네트워크는 10분에 100번 |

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
- **구글 계정은 이메일이 아니라 `sub`로 알아본다.** 처음 온 `sub`만 같은 이메일의 사용자에 잇는다. 그 사용자에 다른 구글 계정이 이미 이어져 있으면 로그인에 실패한다.
- **Gmail·Workspace(`hd`)가 아닌 구글 계정은 이미 있는 사용자에 잇지 않는다.** `email_verified`는 확인한 적이 있다는 뜻일 뿐이라, 주소의 옛 주인이 지금 주인의 계정에 들어올 수 있다.
- **구글 연결은 콜백의 `state`가 시작할 때와 같고, 그 사람이 아직 로그인해 있고, 그사이 비밀번호가 그대로일 때만 한다.** `state`를 보지 않으면 앞 사람이 그만둔 연결에 다음 사람의 구글이 이어진다. 로그인을 보지 않으면 로그아웃한 브라우저에서 다음 사람이 구글 화면으로 되돌아가 자기 계정을 잇는다. 비밀번호를 보지 않으면 옛 비밀번호로 시작해 둔 연결이 재설정 뒤에 끝난다.
- **연결을 끊는 트랜잭션은 `user_identities`를 먼저 지우고 로그인 기록을 지운다.** 구글 로그인은 `recordIdentityLogin`으로 같은 행을 잡으므로, 순서가 바뀌면 끊은 직후에 옛 구글 계정의 로그인이 남는다.
- **비밀번호를 바꾸는 트랜잭션은 `users`를 먼저 고치고 로그인 기록을 지운다.** 로그인은 `lockIfPasswordIs`로 같은 행을 잡으므로, 순서가 바뀌면 옛 비밀번호로 통과한 로그인이 남는다.
- **비밀번호·코드·토큰 원문은 저장하거나 로그에 남기지 않는다.** DB에는 해시만 두고, 값 클래스의 `toString`은 값을 감춘다. 요청 DTO를 `data class`로 만들지 않는다.
- **코드를 확인한 횟수는 `EmailAccountWriter`의 트랜잭션 밖에서 센다.** 안에 넣으면 틀렸을 때 던지는 예외가 횟수까지 되돌려 무한히 시도할 수 있다.
- **가입된 이메일인지 드러내지 않는다.** 로그인 실패는 이유를 구분하지 않고, 없는 이메일도 비밀번호 비교를 한다. 재설정은 사용자 조회부터 응답과 따로 돌린다.
- 서버를 여러 대 띄우면 `CHESSRIEND_JWT_SECRET`을 같은 값으로 맞추고, 구글에 다녀오는 동안 쓰는 서버 메모리 세션(`state`·`nonce`)을 옮겨야 한다.
- 콜백이 돌려보내는 주소(`SocialLoginHandler`의 `*_PATH`)는 프론트 `LoginPage.tsx`·`AccountPage.tsx`와 짝이다.
