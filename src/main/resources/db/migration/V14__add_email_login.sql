-- 이메일 로그인. 비밀번호·코드·링크는 모두 해시만 저장한다.

-- bcrypt 해시. null 이면 구글로만 로그인하는 계정
ALTER TABLE users ADD COLUMN password_hash VARCHAR(100);

-- 코드 확인을 기다리는 가입. 확인이 끝나야 users 에 사용자가 생기므로, 확인하지 않은 가입이 이메일을 차지하지 않는다.
-- 하루 지난 행은 새 가입이 시작될 때 지운다
CREATE TABLE email_signups (
    token_hash      VARCHAR(64)  PRIMARY KEY,   -- 가입하던 화면만 아는 signupId 의 SHA-256
    email           VARCHAR(254) NOT NULL,      -- 소문자로 저장한다. 같은 이메일로 여러 번 시작할 수 있다
    password_hash   VARCHAR(100) NOT NULL,
    code_hash       VARCHAR(64)  NOT NULL,      -- signupId 와 함께 해시한다(6자리만 해시하면 금방 풀린다)
    failed_attempts INT          NOT NULL,
    code_expires_at TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_email_signups_created_at ON email_signups (created_at);

-- 비밀번호 재설정 링크. 한 번 쓰면 그 사용자의 링크를 모두 지운다
CREATE TABLE password_resets (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_password_resets_user_id ON password_resets (user_id);
