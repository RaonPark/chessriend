-- 로그인 사용자. 비밀번호는 이메일 로그인을 만들 때 별도 마이그레이션으로 더한다.

CREATE TABLE users (
    id         BIGINT PRIMARY KEY,
    email      VARCHAR(254) NOT NULL,   -- 소문자로 저장한다
    nickname   VARCHAR(50)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    updated_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_users_email UNIQUE (email)
);

-- 외부 로그인 계정. 구글 계정은 이메일이 아니라 sub 로 알아본다(이메일은 바뀔 수 있다)
CREATE TABLE user_identities (
    provider         VARCHAR(20)  NOT NULL,   -- GOOGLE
    provider_user_id VARCHAR(255) NOT NULL,   -- 구글 sub
    user_id          BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at       TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (provider, provider_user_id),
    CONSTRAINT uq_user_identities_user_provider UNIQUE (user_id, provider)
);

-- 로그인 유지(리프레시 토큰). 원문은 저장하지 않고 SHA-256 해시만 둔다.
-- 만료된 행은 그 사용자가 다시 로그인할 때 지운다
CREATE TABLE login_sessions (
    id         BIGINT PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_login_sessions_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_login_sessions_user_id ON login_sessions (user_id);
