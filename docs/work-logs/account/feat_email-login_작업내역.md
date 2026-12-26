# 로그인 2차 ① — 이메일 가입 · 로그인 · 비밀번호 재설정

> 시안 확정: 2026-12-26 / 계약 확정: 2026-12-26

## 요청

- 이메일과 비밀번호로 가입하고 로그인한다. 가입은 메일로 받은 6자리 코드를 입력해야 끝난다.
- 비밀번호를 잊으면 메일 링크로 새로 정한다.
- 같은 이메일이면 구글 계정과 이메일 계정을 하나로 잇는다.

2차는 PR 둘로 나눈다. 이 문서는 ①이고, ②는 계정 페이지(닉네임·비밀번호 변경)다. 1차는 [feat_login_작업내역.md](feat_login_작업내역.md).

## 시안

`docs/mockups/login-ui.html` A안의 「2차」 상태들. 인증 코드는 밑줄 여섯 개로 보이고 실제 입력칸은 그 위에 투명하게 겹친 하나다(`#A-code`, `#A-codetyping`, `#A-codebad`).

메일 두 통은 `docs/mockups/auth-mail-ui.html` A안(`#A-code`, `#A-reset`, `#A-inbox`). 로그인 카드와 같은 흰 카드에 제목, 코드나 버튼, 쓸 수 있는 시간, 무시해도 된다는 안내만 둔다.

## 계약

### 둘 곳

기존 `user/` 컨텍스트. 메일 발송은 `port/out`에 두고 `adapter/out/mail/`이 SMTP로 구현한다.
`game/`에 있는 접속 IP 묶기(`ClientNetwork`, `ClientNetworks.kt`)를 `shared/`로 옮긴다. 컨텍스트끼리 import할 수 없는데 로그인 제한에도 필요하다.

### DB — `V14__add_email_login.sql`

| 테이블 | 컬럼 | 제약 |
|---|---|---|
| `users` (컬럼 추가) | `password_hash` VARCHAR(100) null 허용 | null이면 구글로만 로그인하는 계정 |
| `email_signups` (가입 진행 중) | `token_hash` VARCHAR(64), `email` VARCHAR(254), `password_hash` VARCHAR(100), `code_hash` VARCHAR(64), `failed_attempts` INT, `code_expires_at`, `created_at` | PK `token_hash`, 인덱스 `created_at` |
| `password_resets` | `token_hash` VARCHAR(64), `user_id`, `expires_at`, `created_at` | PK `token_hash`, 인덱스 `user_id`, FK → `users` CASCADE |

- `users` 행은 코드를 확인한 뒤에만 만든다. 확인하지 않은 가입이 이메일을 차지하지 않는다.
- 하루 지난 `email_signups`와 만료된 `password_resets`는 새 요청이 올 때 지운다.

### API

| 엔드포인트 | 요청 | 응답 (null 없음) | 에러 |
|---|---|---|---|
| `POST /api/auth/signup` | `email`, `password` | 201 `signupId`, `resendAfterSeconds` | 400, 429, 503(메일 발송 실패) |
| `POST /api/auth/signup/resend` | `signupId` | 200 `resendAfterSeconds` | 410(진행 중인 가입 없음), 429, 503 |
| `POST /api/auth/signup/verify` | `signupId`, `code` | 204 + 로그인 쿠키 | 400(코드 틀림), 410(코드를 더 쓸 수 없음) |
| `POST /api/auth/login` | `email`, `password` | 204 + 로그인 쿠키 | 401, 429 |
| `POST /api/auth/password-reset` | `email` | 204 (가입 여부와 상관없이 같음) | 400, 429 |
| `POST /api/auth/password-reset/confirm` | `token`, `password` | 204, 그 사용자의 로그인 모두 끊음 | 400, 410(링크를 더 쓸 수 없음) |

- 모두 `/api/auth/**`라 로그인 없이 열리고, CSRF 토큰은 필요하다. 429에는 `Retry-After`가 붙는다.
- 기존 API의 응답 모양은 바뀌지 않는다. 구글 로그인은 같은 이메일의 이메일 계정이 있으면 실패하지 않고 그 계정에 이어진다.

### 기준

| 항목 | 값 |
|---|---|
| 비밀번호 | 8자 이상 128자 이하. Argon2id(메모리 19MiB, 반복 2, 병렬 1)로 저장 |
| 가입 코드 | 10분, 5번 틀리면 못 씀. 다시 받으면 새 코드로 바뀌고 틀린 횟수도 0부터 |
| 재설정 링크 | 30분, 한 번 |
| 메일 보내기 | 같은 이메일 60초에 1통·1시간에 5통, 같은 IP 1시간에 20통 |
| 로그인 실패 | 같은 이메일·같은 IP로 10분에 10번 틀리면 10분 막음. 비밀번호를 재설정하면 풀림 |

### 같은 이메일일 때

| 이미 있는 계정 | 새로 한 일 | 결과 |
|---|---|---|
| 구글 계정 | 이메일 가입 → 코드 확인 | 그 계정에 비밀번호가 생기고 로그인된다 |
| 구글 계정 | 비밀번호 재설정 | 그 계정에 비밀번호가 생긴다 |
| 이메일 계정 | 구글 로그인 | 그 계정에 구글이 이어지고 로그인된다 |
| 이메일 계정 | 다시 이메일 가입 → 코드 확인 | 새 비밀번호로 바뀌고 로그인된다. 다른 기기는 로그아웃된다 |
| 다른 구글 계정(`sub`)이 이어진 계정 | 구글 로그인 | 1차와 같이 로그인 실패 |

### 프론트

| 경로 | 화면 |
|---|---|
| `/login` | 이메일 로그인 추가. 실패, 막힘, 비밀번호를 바꾼 직후 안내 |
| `/signup` | 가입 → 코드 입력. 새로고침해도 코드 입력 화면이 남는다(`sessionStorage`에 `signupId`와 이메일) |
| `/forgot-password` | 재설정 메일 요청 → 메일을 확인해 주세요. 로그인한 상태에서도 열린다 |
| `/reset-password#token=…` | 새 비밀번호. 로그인한 상태에서도 열린다 |

- `apiFetch`는 `/api/auth/**`의 401에 재발급을 시도하지 않는다. 비밀번호를 틀렸을 때 같은 로그인 요청이 두 번 가면 실패 횟수도 두 번 오른다.
- 막힌 시간은 `Retry-After`를 분으로 올려 보여 준다.

### BE↔FE 값

| 상황 | 백엔드 | 화면 문구 |
|---|---|---|
| 로그인 실패 | 401 | 이메일 또는 비밀번호가 맞지 않습니다. |
| 로그인 막힘 | 429 | 로그인을 너무 많이 시도했습니다. N분 뒤에 다시 시도해 주세요. |
| 메일 요청이 너무 잦음 | 429 | 메일을 너무 많이 요청했습니다. N분 뒤에 다시 시도해 주세요. |
| 메일 발송 실패 | 503 | 메일 발송에 실패했습니다. 다시 시도해 주세요. |
| 코드 틀림 | 400 | 코드가 맞지 않습니다. |
| 코드를 더 쓸 수 없음 | 410 | 이 코드는 더 쓸 수 없습니다. 코드를 다시 받아 주세요. |
| 링크를 더 쓸 수 없음 | 410 | 이 링크는 더 쓸 수 없습니다. 재설정 메일을 다시 받아 주세요. |

### 메일

| 종류 | 제목 | 본문 |
|---|---|---|
| 가입 코드 | Chessriend 인증 코드 418203 | 가입 화면에 아래 코드를 입력해 주세요. / **418203** / 10분 동안 쓸 수 있습니다. 가입한 적이 없다면 이 메일을 무시해 주세요. |
| 재설정 | Chessriend 비밀번호 재설정 | 아래 링크에서 새 비밀번호를 정해 주세요. / 링크 / 30분 동안 한 번만 쓸 수 있습니다. 요청한 적이 없다면 이 메일을 무시해 주세요. 비밀번호는 바뀌지 않습니다. |

### 설정 (환경변수)

| 이름 | 기본값 | 뜻 |
|---|---|---|
| `MAIL_USERNAME` | (없음) | Gmail 주소. 비면 앱은 뜨고 메일 발송만 실패한다 |
| `MAIL_PASSWORD` | (없음) | Gmail 앱 비밀번호 16자리. 계정 비밀번호가 아니다 |
| `MAIL_HOST` / `MAIL_PORT` | `smtp.gmail.com` / `587` | Resend로 바꿀 때 고친다 |
| `MAIL_FROM` | `MAIL_USERNAME`과 같음 | 보내는 주소 |

### 정한 이유

| 결정 | 이유 |
|---|---|
| 코드는 그 가입 화면(`signupId`)에서만 맞는다 | 이메일로만 찾으면, 남이 내 이메일로 먼저 가입을 시작했을 때 내가 받은 코드로 남의 비밀번호가 확정될 수 있다 |
| 코드는 `signupId`와 함께 해시한다 | 6자리는 경우의 수가 적어 코드만 해시하면 DB가 새어 나갔을 때 바로 풀린다. `signupId` 원문은 DB에 없다 |
| 재설정 요청은 항상 204이고 메일은 응답한 뒤에 보낸다 | 응답 내용이나 걸린 시간으로 가입 여부를 알 수 없게 한다. 발송에 실패해도 화면에는 나오지 않고 서버 로그에만 남는다 |
| 없는 이메일로 로그인해도 비밀번호 계산을 한 번 한다 | 응답 시간으로 가입 여부를 알 수 없게 한다 |
| 로그인 막힘은 이메일만이 아니라 IP와 함께 센다 | 이메일만 세면 남이 일부러 틀려서 내 계정을 잠글 수 있다 |
| 비밀번호는 bcrypt가 아니라 Argon2id로 저장한다 | OWASP가 새 서비스에 먼저 권하고, 메모리를 많이 써서 GPU로 대입하기 어렵다. bcrypt의 72바이트 제한도 없다. 저장된 비밀번호가 하나도 없을 때 정해서 옮기는 코드가 없다. PBKDF2는 메모리를 거의 쓰지 않아 뺐다 |
| 막힘을 세는 키에 저장된 비밀번호 해시도 넣는다 | 재설정하면 키가 달라져 어느 IP에서든 바로 풀린다. IP마다 찾아다니며 지울 필요가 없다 |
| 코드와 비밀번호는 비교하기 전에 횟수부터 센다 | 비교한 뒤에 세면 한꺼번에 여러 개를 보내 제한을 넘길 수 있다 |
| 코드 다시 받기는 메일을 보낸 뒤에 저장된 코드를 바꾼다 | 발송에 실패해도 이미 받은 코드를 계속 쓸 수 있다 |
| 재설정 토큰은 주소의 `#` 뒤에 둔다 | `#` 뒤는 서버로 가지 않아 접속 로그에 남지 않는다 |
| 비밀번호 계산과 메일 발송은 요청 스레드에서 하지 않는다 | Argon2id는 CPU와 메모리를 많이 쓰고 SMTP는 블로킹이다. 각각 `Dispatchers.Default`·`Dispatchers.IO`에서 한다 |
| 메일 상태를 `/actuator/health`에서 뺀다 | 켜 두면 상태를 볼 때마다 SMTP에 접속하고, 메일이 안 되면 앱 전체가 DOWN이 된다 |

## 구현

### 백엔드

- `user/domain/`: `EmailLogin.kt`, `EmailSignup.kt`, `PasswordResetToken.kt`, `SecretTokens.kt`
- `user/application/`: `EmailSignupService`, `EmailLoginService`, `PasswordResetService`, `EmailAccountWriter`(확인 뒤의 저장을 한 트랜잭션으로), `LoginSessionOpener`(구글과 함께 쓰는 로그인 처리), `AuthLimiters.kt`
- `user/adapter/`: `EmailAuthController`, `EmailSignupPersistenceAdapter`, `PasswordResetPersistenceAdapter`, `Argon2PasswordHasher`, `SmtpAuthMailSender`, `AuthMailHtml`(메일 모습. 표와 태그 안 스타일만 쓴다)
- `LoginService`: 처음 온 구글 계정은 같은 이메일의 사용자에 잇는다(1차에서는 거절했다)

### 프론트 (`features/auth/`)

| 컴포넌트 | 쓰는 곳 |
|---|---|
| `LoginPage`, `SignupPage`(→ `SignupForm`, `SignupCodeForm`), `ForgotPasswordPage`, `ResetPasswordPage` | 라우트마다 하나 |
| `AuthCard`, `AuthField`, `AuthError`·`AuthDone`, `GoogleLoginLink`·`OrDivider` | 네 페이지의 공용 틀·입력칸·알림·구글 버튼 |
| `CodeField` | 밑줄 여섯 개. 투명한 입력칸 하나가 위에 겹쳐 있어 붙여넣기와 자동 완성이 된다. 커서 모양은 `auth.css` |
| `ResendButton` | 다시 보낼 수 있을 때까지 남은 초를 보여 주고 꺼 둔다 |

시안에 없던 문구: 「코드 6자리를 입력해 주세요.」, 「이메일 주소를 확인해 주세요.」, 「비밀번호를 입력해 주세요.」, 「비밀번호가 너무 깁니다.」, 「가입 시간이 지났습니다. 다시 가입해 주세요.」(가입을 시작하고 하루가 지남)

### 함께 고친 것

- `LocalRateLimiter`가 30분 동안 안 쓴 기록을 지워, 1시간짜리 제한이 30분만 쉬면 풀렸다. 2시간으로 늘리고 그보다 긴 윈도우는 받지 않는다.
- `V14` 파일의 주석에는 「bcrypt 해시」로 남아 있다. 개발 DB에 이미 적용한 파일이라 고치지 않았다.
- 읽을 수 없는 요청 본문이 500이었는데 400으로 바꿨다. 모든 API에 적용된다.

## 확인한 것

- 백엔드 전체 테스트, 프론트 전체 테스트·lint·빌드
- 버릴 DB와 테스트용 메일함(Mailpit)으로 띄운 서버에서: 가입, 틀린 코드, 5번 틀림, 새로고침 뒤 이어 입력, 코드 다시 받기, 로그인, 10번 틀려 막힘, 재설정, 쓴 링크, 옛 비밀번호 거절. DB에는 해시만 있고 서버 로그에 비밀번호·링크·이메일이 없다
- 메일 서버를 끈 상태: 가입은 503, 재설정 요청은 204
- 실제 Gmail(버릴 DB): 가입 코드 메일로 가입, 재설정 메일의 링크로 비밀번호 변경, 옛 비밀번호 거절. `MAIL_PASSWORD`가 비어 있거나 이름이 틀려도 Gmail은 틀린 비밀번호와 같은 `535 BadCredentials`로 답한다

## 남은 것

- 구글 계정과 이메일 계정을 잇는 것은 자동 테스트로만 확인했다. 실제 구글 계정으로는 해 보지 않았다.
- 비밀번호를 재설정하면 다른 기기는 재발급이 막혀 끊긴다. 이미 나간 액세스 토큰이 끝나는 길어야 15분 동안은 쓸 수 있다.
- 2차 ②: 계정 페이지(닉네임·비밀번호 변경, 로그인 방법)
