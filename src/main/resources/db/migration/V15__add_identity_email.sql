-- 외부 계정의 이메일. 계정 페이지에 보여 주기만 하고, 사용자를 찾거나 잇는 데 쓰지 않는다.
-- 이미 이어진 계정은 null 이고, 다음에 그 계정으로 로그인할 때 채운다
ALTER TABLE user_identities
    ADD COLUMN email VARCHAR(254);
